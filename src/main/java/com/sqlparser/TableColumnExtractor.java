package com.sqlparser;

import com.facebook.presto.sql.tree.*;
import com.google.common.collect.ImmutableList;

import java.util.*;

/**
 * Visitor class to extract table and column information from SQL queries
 */
public class TableColumnExtractor extends DefaultTraversalVisitor<Void, Void> {
    
    private final Map<String, Set<String>> tableColumns = new LinkedHashMap<>();
    private final Set<String> ambiguousColumns = new LinkedHashSet<>();
    private String currentTableContext = null;
    
    
    public Map<String, Set<String>> getTableColumns() {
        return tableColumns;
    }
    
    public Set<String> getAmbiguousColumns() {
        return ambiguousColumns;
    }
    
    @Override
    protected Void visitTable(Table node, Void context) {
        String tableName = node.getName().toString();
        
        // Remove quotes if present
        tableName = tableName.replaceAll("\"", "");
        
        // Initialize table in map if not present
        if (!tableColumns.containsKey(tableName)) {
            tableColumns.put(tableName, new LinkedHashSet<>());
        }
        
        return super.visitTable(node, context);
    }
    
    @Override
    protected Void visitSelect(Select node, Void context) {
        // Process SELECT items
        for (SelectItem item : node.getSelectItems()) {
            if (item instanceof SingleColumn) {
                SingleColumn column = (SingleColumn) item;
                
                Expression expression = column.getExpression();
                processExpression(expression);
            } else if (item instanceof AllColumns) {
                AllColumns allColumns = (AllColumns) item;
                
                // Handle qualified wildcard (e.g., table.*)
                if (allColumns.getPrefix().isPresent()) {
                    String prefix = allColumns.getPrefix().get().toString();
                    String tableName = prefix;
                    
                    if (!tableColumns.containsKey(tableName)) {
                        tableColumns.put(tableName, new LinkedHashSet<>());
                    }
                    tableColumns.get(tableName).add("*");
                } else {
                    // Handle unqualified wildcard (*)
                    // Add to all tables or mark as ambiguous
                    if (tableColumns.isEmpty()) {
                        ambiguousColumns.add("*");
                    } else {
                        for (String table : tableColumns.keySet()) {
                            tableColumns.get(table).add("*");
                        }
                    }
                }
            }
        }
        
        return super.visitSelect(node, context);
    }
    
    private void processExpression(Expression expression) {
        if (expression instanceof DereferenceExpression) {
            DereferenceExpression deref = (DereferenceExpression) expression;
            String columnName = deref.getField().getValue();
            
            // Get the base name
            Expression base = deref.getBase();
            if (base instanceof Identifier) {
                String tableRef = ((Identifier) base).getValue();
                String tableName = tableRef;
                
                if (!tableColumns.containsKey(tableName)) {
                    tableColumns.put(tableName, new LinkedHashSet<>());
                }
                tableColumns.get(tableName).add(columnName);
            }
        } else if (expression instanceof Identifier) {
            // Unqualified column reference
            String columnName = ((Identifier) expression).getValue();
            
            // If we have multiple tables, it's ambiguous
            if (tableColumns.size() > 1) {
                ambiguousColumns.add(columnName);
            } else if (tableColumns.size() == 1) {
                // Add to the single table
                String tableName = tableColumns.keySet().iterator().next();
                tableColumns.get(tableName).add(columnName);
            } else {
                // No table context yet
                ambiguousColumns.add(columnName);
            }
        } else if (expression instanceof FunctionCall) {
            // Process function arguments
            FunctionCall funcCall = (FunctionCall) expression;
            for (Expression arg : funcCall.getArguments()) {
                processExpression(arg);
            }
        } else if (expression instanceof ComparisonExpression) {
            ComparisonExpression comp = (ComparisonExpression) expression;
            processExpression(comp.getLeft());
            processExpression(comp.getRight());
        } else if (expression instanceof LogicalBinaryExpression) {
            LogicalBinaryExpression logical = (LogicalBinaryExpression) expression;
            processExpression(logical.getLeft());
            processExpression(logical.getRight());
        } else if (expression instanceof LikePredicate) {
            LikePredicate like = (LikePredicate) expression;
            processExpression(like.getValue());
        } else if (expression instanceof InPredicate) {
            InPredicate in = (InPredicate) expression;
            processExpression(in.getValue());
            processExpression(in.getValueList());
        } else if (expression instanceof BetweenPredicate) {
            BetweenPredicate between = (BetweenPredicate) expression;
            processExpression(between.getValue());
            processExpression(between.getMin());
            processExpression(between.getMax());
        } else if (expression instanceof ArithmeticBinaryExpression) {
            ArithmeticBinaryExpression arith = (ArithmeticBinaryExpression) expression;
            processExpression(arith.getLeft());
            processExpression(arith.getRight());
        } else if (expression instanceof Cast) {
            Cast cast = (Cast) expression;
            processExpression(cast.getExpression());
        } else if (expression instanceof NotExpression) {
            NotExpression not = (NotExpression) expression;
            processExpression(not.getValue());
        } else if (expression instanceof IsNullPredicate) {
            IsNullPredicate isNull = (IsNullPredicate) expression;
            processExpression(isNull.getValue());
        } else if (expression instanceof IsNotNullPredicate) {
            IsNotNullPredicate isNotNull = (IsNotNullPredicate) expression;
            processExpression(isNotNull.getValue());
        } else if (expression instanceof SubqueryExpression) {
            // Handle subqueries in expressions (e.g., IN clause)
            SubqueryExpression subquery = (SubqueryExpression) expression;
            visitSubqueryExpression(subquery, null);
        }
    }
    
    @Override
    protected Void visitQuerySpecification(QuerySpecification node, Void context) {
        // Process FROM clause first to establish table context
        if (node.getFrom().isPresent()) {
            process(node.getFrom().get(), context);
        }
        
        // Process SELECT clause
        process(node.getSelect(), context);
        
        // Process WHERE clause
        if (node.getWhere().isPresent()) {
            processExpression(node.getWhere().get());
        }
        
        // Process GROUP BY clause
        if (node.getGroupBy().isPresent()) {
            GroupBy groupBy = node.getGroupBy().get();
            for (GroupingElement element : groupBy.getGroupingElements()) {
                if (element instanceof SimpleGroupBy) {
                    SimpleGroupBy simpleGroupBy = (SimpleGroupBy) element;
                    for (Expression expr : simpleGroupBy.getExpressions()) {
                        processExpression(expr);
                    }
                }
            }
        }
        
        // Process HAVING clause
        if (node.getHaving().isPresent()) {
            processExpression(node.getHaving().get());
        }
        
        // Process ORDER BY clause
        if (node.getOrderBy().isPresent()) {
            OrderBy orderBy = node.getOrderBy().get();
            for (SortItem sortItem : orderBy.getSortItems()) {
                processExpression(sortItem.getSortKey());
            }
        }
        
        return null;
    }
    
    @Override
    protected Void visitJoin(Join node, Void context) {
        // Process both sides of the join
        process(node.getLeft(), context);
        process(node.getRight(), context);
        
        // Process join criteria
        if (node.getCriteria().isPresent()) {
            JoinCriteria criteria = node.getCriteria().get();
            if (criteria instanceof JoinOn) {
                JoinOn joinOn = (JoinOn) criteria;
                processExpression(joinOn.getExpression());
            } else if (criteria instanceof JoinUsing) {
                JoinUsing joinUsing = (JoinUsing) criteria;
                for (Identifier column : joinUsing.getColumns()) {
                    // These columns could belong to either table in the join
                    ambiguousColumns.add(column.getValue());
                }
            }
        }
        
        return null;
    }
    
    @Override
    protected Void visitSubqueryExpression(SubqueryExpression node, Void context) {
        // Create a new extractor for the subquery
        TableColumnExtractor subqueryExtractor = new TableColumnExtractor();
        subqueryExtractor.process(node.getQuery(), context);
        
        // Merge results from subquery
        for (Map.Entry<String, Set<String>> entry : subqueryExtractor.getTableColumns().entrySet()) {
            if (!tableColumns.containsKey(entry.getKey())) {
                tableColumns.put(entry.getKey(), new LinkedHashSet<>());
            }
            tableColumns.get(entry.getKey()).addAll(entry.getValue());
        }
        
        // Don't add ambiguous columns from subqueries to parent
        // ambiguousColumns.addAll(subqueryExtractor.getAmbiguousColumns());
        
        return null;
    }
    
    @Override
    protected Void visitUnion(Union node, Void context) {
        // Process all relations in the union separately and merge
        for (Relation relation : node.getRelations()) {
            // Each UNION branch maintains its own context
            TableColumnExtractor unionExtractor = new TableColumnExtractor();
            unionExtractor.process(relation, context);
            
            // Merge results
            for (Map.Entry<String, Set<String>> entry : unionExtractor.getTableColumns().entrySet()) {
                if (!tableColumns.containsKey(entry.getKey())) {
                    tableColumns.put(entry.getKey(), new LinkedHashSet<>());
                }
                tableColumns.get(entry.getKey()).addAll(entry.getValue());
            }
        }
        return null;
    }
    
    @Override
    protected Void visitIntersect(Intersect node, Void context) {
        // Process all relations in the intersect separately and merge
        for (Relation relation : node.getRelations()) {
            // Each INTERSECT branch maintains its own context
            TableColumnExtractor intersectExtractor = new TableColumnExtractor();
            intersectExtractor.process(relation, context);
            
            // Merge results
            for (Map.Entry<String, Set<String>> entry : intersectExtractor.getTableColumns().entrySet()) {
                if (!tableColumns.containsKey(entry.getKey())) {
                    tableColumns.put(entry.getKey(), new LinkedHashSet<>());
                }
                tableColumns.get(entry.getKey()).addAll(entry.getValue());
            }
        }
        return null;
    }
}