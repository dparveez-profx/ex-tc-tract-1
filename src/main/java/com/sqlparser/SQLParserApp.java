package com.sqlparser;

import com.facebook.presto.sql.parser.SqlParser;
import com.facebook.presto.sql.tree.Statement;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;

/**
 * Main application class for SQL parser
 */
public class SQLParserApp {
    
    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Usage: java -jar sql-parser.jar <sql-file>");
            System.exit(1);
        }
        
        String sqlFilePath = args[0];
        
        try {
            // Read SQL query from file
            String sqlQuery = readFile(sqlFilePath);
            
            // Parse the SQL query
            SqlParser parser = new SqlParser();
            Statement statement = parser.createStatement(sqlQuery);
            
            // Extract table and column information
            TableColumnExtractor extractor = new TableColumnExtractor();
            extractor.process(statement, null);
            
            // Prepare output
            Map<String, Object> output = new LinkedHashMap<>();
            
            // Convert table-column map to output format
            Map<String, List<String>> tableColumnsOutput = new LinkedHashMap<>();
            for (Map.Entry<String, Set<String>> entry : extractor.getTableColumns().entrySet()) {
                tableColumnsOutput.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
            output.put("tables", tableColumnsOutput);
            
            // Add ambiguous columns if any
            if (!extractor.getAmbiguousColumns().isEmpty()) {
                output.put("ambiguous_columns", new ArrayList<>(extractor.getAmbiguousColumns()));
            }
            
            // Write to JSON file
            writeJsonToFile(output, "result.json");
            
            System.out.println("Successfully parsed SQL query.");
            System.out.println("Results written to result.json");
            
        } catch (IOException e) {
            System.err.println("Error reading SQL file: " + e.getMessage());
            System.exit(1);
        } catch (Exception e) {
            System.err.println("Error parsing SQL query: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }
    
    private static String readFile(String filePath) throws IOException {
        return new String(Files.readAllBytes(Paths.get(filePath)));
    }
    
    private static void writeJsonToFile(Map<String, Object> data, String filePath) throws IOException {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        String json = gson.toJson(data);
        
        try (FileWriter writer = new FileWriter(filePath)) {
            writer.write(json);
        }
    }
}

