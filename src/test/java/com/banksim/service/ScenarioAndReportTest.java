package com.banksim.service;

import com.banksim.engine.SimulationEngine;
import com.banksim.engine.SimulationEngine.Config;
import com.banksim.engine.SimulationEngine.OperationMix;
import com.banksim.domain.strategy.QueueMode;
import java.math.BigDecimal;
import java.util.List;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ScenarioAndReportTest {
    @TempDir Path directory;
    @Test void scenarioRoundTripPreservesTheGeneratedWorkload() throws Exception {
        var config = new Config(3, 1.5, 9, 48, -105, new BigDecimal("510.25"),
                QueueMode.PRIORITY, 2, new BigDecimal("0.05"), new BigDecimal("25.00"), 4, 3);
        var store = new ScenarioStore(); Path path = directory.resolve("scenario.properties"); store.save(path, config);
        assertEquals(config, store.load(path));
        var a = new SimulationEngine(config); var b = new SimulationEngine(store.load(path));
        a.generateCustomers(); b.generateCustomers(); assertEquals(a.customers(), b.customers());
        Files.writeString(path, "version=99\n"); assertThrows(java.io.IOException.class, () -> store.load(path));
        Files.writeString(path, "version=1\ntellers=2\n"); assertThrows(java.io.IOException.class, () -> store.load(path));
    }
    @Test void customBankNamesAndOperationMixSurviveScenarioSaveAndAppearInTheReport() throws Exception {
        var config = Config.defaults().toBuilder().bankCount(5)
                .bankNames(List.of("North", "South", "East", "West", "Central"))
                .operationMix(new OperationMix(50, 20, 20, 10)).build();
        Path scenario = directory.resolve("custom.properties");
        new ScenarioStore().save(scenario, config);
        assertEquals(config, new ScenarioStore().load(scenario));
        var sample = new ScenarioStore().load(Path.of("scenarios/custom-network.properties"));
        assertEquals(5, sample.bankCount());
        assertEquals("Central Bank", sample.bankName(4));
        assertEquals(new OperationMix(40, 20, 30, 10), sample.operationMix());
        var engine = new SimulationEngine(config);
        engine.generateCustomers();
        Path report = directory.resolve("custom.zip");
        new ReportExporter().export(report, engine);
        try (ZipFile zip = new ZipFile(report.toFile())) {
            String summary = new String(zip.getInputStream(zip.getEntry("summary.csv")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(summary.contains("\"Configured deposit probability %\",\"50\""));
            assertTrue(summary.contains("\"Configured transfer probability %\",\"20\""));
        }
    }
    @Test void queuePolicyPresetsUseTheSameGeneratedWorkload() throws Exception {
        var store = new ScenarioStore();
        var fifo = new SimulationEngine(store.load(Path.of("scenarios/baseline.properties")));
        var priority = new SimulationEngine(store.load(Path.of("scenarios/baseline-priority.properties")));
        fifo.generateCustomers();
        priority.generateCustomers();
        assertEquals(fifo.customers(), priority.customers());
        assertEquals(QueueMode.FIFO, fifo.config().queueMode());
        assertEquals(QueueMode.PRIORITY, priority.config().queueMode());
    }
    @Test void comparisonDoesNotMutateLiveRunAndUsesSameSeed() {
        var live = new SimulationEngine(Config.defaults()); live.generateCustomers(); live.step();
        var customers = live.customers(); var accounts = live.accounts(); var metrics = live.metrics();
        var result = new StaffingComparison().compare(live.config());
        assertEquals(4, result.size()); assertEquals(customers, live.customers());
        assertEquals(accounts, live.accounts()); assertEquals(metrics, live.metrics());
        for (var row : result) {
            var direct = new SimulationEngine(Config.defaults().toBuilder()
                    .tellersPerBank(row.tellersPerBank()).build());
            direct.generateCustomers(); direct.runToCompletion(); assertEquals(direct.metrics(), row.metrics());
            assertEquals(36, row.metrics().served());
        }
        assertTrue(result.getLast().metrics().averageWait() <= result.getFirst().metrics().averageWait());
    }
    @Test void repeatedComparisonIsReproducibleAndShowsSeedVariation() {
        var config = Config.defaults();
        var comparison = new StaffingComparison();
        var first = comparison.compareAcrossSeeds(config, 20);
        assertEquals(first, comparison.compareAcrossSeeds(config, 20));
        assertEquals(4, first.size());
        for (var result : first) {
            assertEquals(20, result.runs());
            assertTrue(result.minWait() <= result.meanWait());
            assertTrue(result.meanWait() <= result.maxWait());
        }
        assertThrows(IllegalArgumentException.class, () -> comparison.compareAcrossSeeds(config, 1));
    }
    @Test void zipReportIncludesReconciledBalancesAuditAndQueueHistory() throws Exception {
        var e = new SimulationEngine(Config.defaults()); e.generateCustomers(); e.runToCompletion();
        Path file = directory.resolve("report.zip"); new ReportExporter().export(file, e);
        try (ZipFile zip = new ZipFile(file.toFile(), StandardCharsets.UTF_8)) {
            assertEquals(7, zip.size());
            String summary = new String(zip.getInputStream(zip.getEntry("summary.csv")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(summary.contains("\"Total closing balance\",\"" + e.metrics().totalBalance() + "\""));
            assertTrue(summary.contains("\"Generated loan requests\",\"" + e.generatedLoanRequests() + "\""));
            assertTrue(summary.contains("\"Configured loan request probability %\",\"10\""));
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
    @Test void reportDistinguishesReadyFromCompletedEmptyRun() throws Exception {
        var config = Config.defaults().toBuilder().customers(0).build();
        var engine = new SimulationEngine(config);
        Path file = directory.resolve("report.zip");
        var exporter = new ReportExporter();
        exporter.export(file, engine);
        try (ZipFile zip = new ZipFile(file.toFile())) {
            String summary = new String(zip.getInputStream(zip.getEntry("summary.csv")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(summary.contains("\"Status\",\"Ready\""));
        }
        engine.generateCustomers();
        exporter.export(file, engine);
        try (ZipFile zip = new ZipFile(file.toFile())) {
            String summary = new String(zip.getInputStream(zip.getEntry("summary.csv")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(summary.contains("\"Status\",\"Finished\""));
        }
    }
}
