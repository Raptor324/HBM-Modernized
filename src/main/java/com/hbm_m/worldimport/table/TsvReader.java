package com.hbm_m.worldimport.table;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Minimal TSV resource reader ignoring blank lines, {@code #} comments, and the header line. */
public final class TsvReader {

    private TsvReader() {}

    public static List<String[]> read(String resourcePath, int minColumns) {
        List<String[]> out = new ArrayList<>();
        try (InputStream in = TsvReader.class.getResourceAsStream(resourcePath)) {
            if (in == null) return out;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                boolean headerSeen = false;
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    if (!headerSeen) {
                        headerSeen = true;
                        continue;
                    }
                    String[] parts = line.split("\t", -1);
                    String[] padded = new String[Math.max(minColumns, parts.length)];
                    for (int i = 0; i < padded.length; i++) {
                        padded[i] = i < parts.length ? parts[i].trim() : "";
                    }
                    out.add(padded);
                }
            }
        } catch (IOException ignored) {
        }
        return out;
    }
}
