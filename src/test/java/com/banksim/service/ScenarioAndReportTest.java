package com.banksim.service;

import com.banksim.engine.SimulationEngine;
import com.banksim.engine.SimulationEngine.Config;
import com.banksim.domain.strategy.QueueMode;
import java.math.BigDecimal;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ScenarioAndReportTest {
    @TempDir Path directory;
    @Test void scenarioRoundTripPreservesTheGeneratedWorkload() throws Exception {
        var config = new Config(3, 1.5, 9, 48, -105, new BigDecimal("510.25"), QueueMode.PRIORITY);
        var store = new ScenarioStore(); Path path = directory.resolve("scenario.properties"); store.save(path, config);
        assertEquals(config, store.load(path));
        var a = new SimulationEngine(config); var b = new SimulationEngine(store.load(path));
        a.generateCustomers(); b.generateCustomers(); assertEquals(a.customers(), b.customers());
        Files.writeString(path, "version=99\n"); assertThrows(java.io.IOException.class, () -> store.load(path));
        Files.writeString(path, "version=1\ntellers=2\n"); assertThrows(java.io.IOException.class, () -> store.load(path));
    }
    @Test void comparisonDoesNotMutateLiveRunAndUsesSameSeed() {
        var live = new SimulationEngine(Config.defaults()); live.generateCustomers(); live.step();
        var customers = live.customers(); var accounts = live.accounts(); var metrics = live.metrics();
        var result = new StaffingComparison().compare(live.config());
        assertEquals(4, result.size()); assertEquals(customers, live.customers());
        assertEquals(accounts, live.accounts()); assertEquals(metrics, live.metrics());
        for (var row : result) {
            var direct = new SimulationEngine(new Config(row.tellersPerBank(), 1.8, 8, 36, 42, new BigDecimal("1000")));
            direct.generateCustomers(); direct.runToCompletion(); assertEquals(direct.metrics(), row.metrics());
            assertEquals(36, row.metrics().served());
        }
        assertTrue(result.getLast().metrics().averageWait() <= result.getFirst().metrics().averageWait());
    }
    @Test void zipReportIncludesReconciledBalancesAuditAndQueueHistory() throws Exception {
        var e = new SimulationEngine(Config.defaults()); e.generateCustomers(); e.runToCompletion();
        Path file = directory.resolve("report.zip"); new ReportExporter().export(file, e);
        try (ZipFile zip = new ZipFile(file.toFile(), StandardCharsets.UTF_8)) {
            assertEquals(7, zip.size());
            String summary = new String(zip.getInputStream(zip.getEntry("summary.csv")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(summary.contains("\"Total closing balance\",\"" + e.metrics().totalBalance() + "\""));
            assertTrue(summary.contains("\"Status\",\"Finished\""));
            assertEquals(37, new String(zip.getInputStream(zip.getEntry("transaction-audit.csv")).readAllBytes(), StandardCharsets.UTF_8).lines().count());
            assertEquals(74, new String(zip.getInputStream(zip.getEntry("queue-history.csv")).readAllBytes(), StandardCharsets.UTF_8).lines().count());
        }
    }
    @Test void reportLabelsPartialRunsAndQuotesCsvValues() throws Exception {
        var e = new SimulationEngine(Config.defaults()); e.generateCustomers();
        Path file = directory.resolve("report.zip"); new ReportExporter().export(file, e);
        try (ZipFile zip = new ZipFile(file.toFile())) {
            assertTrue(new String(zip.getInputStream(zip.getEntry("summary.csv")).readAllBytes(), StandardCharsets.UTF_8).contains("Partial run"));
        }
        assertEquals("\"a, b\",\"a\"\"b\",\"'=1+1\",\"-2\"\r\n", ReportExporter.row("a, b", "a\"b", "=1+1", -2));
    }
}
