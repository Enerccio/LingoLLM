package com.github.enerccio.lingollm;

import com.github.enerccio.llm.commons.DatabaseCheck;

import java.util.ArrayList;
import java.util.List;

/**
 * LingoLLM's database: its Flyway history ({@code classpath:migration}, the platform's tables included) and the tables
 * every LingoLLM database has, which the start, a restore and the backup before a migration check. Set on the
 * {@code configuration} bean ({@code databaseSchema}).
 */
public final class LingoLLMDatabase {

    public static final DatabaseCheck.Schema SCHEMA = new DatabaseCheck.Schema("classpath:migration", coreTables());

    private LingoLLMDatabase() {
    }

    private static List<String> coreTables() {
        List<String> tables = new ArrayList<>(DatabaseCheck.Schema.PLATFORM.coreTables());
        tables.add("languages");
        return List.copyOf(tables);
    }
}
