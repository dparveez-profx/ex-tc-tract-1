# SQL Parser - Table and Column Extractor

A console-based Java program that extracts table and column names from SQL queries and outputs them in JSON format.

## Features

- Extracts table names and their associated columns from SQL queries
- Handles standard SQL operations:
  - SELECT statements with single or multiple columns
  - WHERE clauses with single or multiple conditions
  - FROM clauses
  - All types of JOINs (INNER, LEFT, RIGHT, CROSS, etc.)
  - GROUP BY and HAVING clauses
  - Nested subqueries (including correlated subqueries)
  - UNION and INTERSECT operations
  - LIKE operators
  - Wildcards (*) - both qualified (table.*) and unqualified
- Captures ambiguous columns separately (when columns cannot be definitively associated with a specific table)
- Outputs results in JSON format

## Requirements

- Java 11 or higher
- Maven 3.6 or higher


## Output Format

The output JSON has the following structure:

```json
{
  "tables": {
    "table_name1": ["column1", "column2", "*"],
    "table_name2": ["column3", "column4"]
  },
  "ambiguous_columns": ["column5", "column6"]
}
```

- `tables`: A map where keys are table names and values are arrays of column names used from that table
- `ambiguous_columns`: (optional) An array of column names that could not be definitively associated with a specific table
- The wildcard `*` is noted when used with a table name

## Examples

### Example 1: Simple JOIN with WHERE clause

**Input** (`test_query1.sql`):
```sql
SELECT e.employee_id, e.first_name, e.last_name, d.department_name, s.salary
FROM employees e
INNER JOIN departments d ON e.department_id = d.department_id
LEFT JOIN salaries s ON e.employee_id = s.employee_id
WHERE e.hire_date > '2020-01-01' AND d.location = 'New York'
```

## License

This project is provided as-is for educational and development purposes.

