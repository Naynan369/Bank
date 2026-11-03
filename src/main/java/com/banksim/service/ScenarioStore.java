package com.banksim.service;

import com.banksim.domain.strategy.QueueMode;
import com.banksim.engine.SimulationEngine.Config;
import com.banksim.engine.SimulationEngine.OperationMix;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

/** Versioned, readable scenario settings. A scenario is a recipe, not a paused-run save. */
public final class ScenarioStore {
    public void save(Path file, Config config) throws IOException {
        Properties properties = new Properties();
        properties.setProperty("version", "1");
        properties.setProperty("tellers", Integer.toString(config.tellersPerBank()));
        properties.setProperty("banks", Integer.toString(config.bankCount()));
        properties.setProperty("bankNames", String.join(",", config.bankNames()));
        properties.setProperty("depositShare", Integer.toString(config.operationMix().deposits()));
        properties.setProperty("withdrawalShare", Integer.toString(config.operationMix().withdrawals()));
        properties.setProperty("transferShare", Integer.toString(config.operationMix().transfers()));
        properties.setProperty("loanShare", Integer.toString(config.operationMix().loans()));
        properties.setProperty("accountsPerBank", Integer.toString(config.accountsPerBank()));
        properties.setProperty("branches", Integer.toString(config.branchesPerBank()));
        properties.setProperty("annualLoanInterestRate", config.annualLoanInterestRate().toPlainString());
        properties.setProperty("tellerCostPerHour", config.tellerCostPerHour().toPlainString());
        properties.setProperty("arrivalMean", Double.toString(config.meanInterarrival()));
        properties.setProperty("serviceMean", Double.toString(config.meanService()));
        properties.setProperty("customers", Integer.toString(config.customers()));
        properties.setProperty("seed", Long.toString(config.seed()));
        properties.setProperty("openingBalance", config.openingBalance().toPlainString());
        properties.setProperty("queueMode", config.queueMode().name());

        Path temp = Files.createTempFile(file.toAbsolutePath().getParent(), ".scenario-", ".tmp");
        try {
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                properties.store(writer, "Bank Simulation Studio — seeded scenario; no manual customers or run state");
            }
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public Config load(Path file) throws IOException {
        Properties p = new Properties();
        try {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { p.load(reader); }
            if (!"1".equals(p.getProperty("version"))) throw new IllegalArgumentException();
            String names = p.getProperty("bankNames", String.join(",", Config.defaults().bankNames()));
            return Config.builder()
                    .tellersPerBank(Integer.parseInt(p.getProperty("tellers")))
                    .meanInterarrival(Double.parseDouble(p.getProperty("arrivalMean")))
                    .meanService(Double.parseDouble(p.getProperty("serviceMean")))
                    .customers(Integer.parseInt(p.getProperty("customers")))
                    .seed(Long.parseLong(p.getProperty("seed")))
                    .openingBalance(new java.math.BigDecimal(p.getProperty("openingBalance")))
                    .queueMode(QueueMode.valueOf(p.getProperty("queueMode")))
                    .branchesPerBank(Integer.parseInt(p.getProperty("branches", "2")))
                    .annualLoanInterestRate(new java.math.BigDecimal(p.getProperty("annualLoanInterestRate", "0.05")))
                    .tellerCostPerHour(new java.math.BigDecimal(p.getProperty("tellerCostPerHour", "25.00")))
                    .bankCount(Integer.parseInt(p.getProperty("banks", "3")))
                    .accountsPerBank(Integer.parseInt(p.getProperty("accountsPerBank", "2")))
                    .bankNames(names.isBlank() ? List.of()
                            : Arrays.stream(names.split(",", -1)).map(String::trim).toList())
                    .operationMix(new OperationMix(
                            Integer.parseInt(p.getProperty("depositShare", "30")),
                            Integer.parseInt(p.getProperty("withdrawalShare", "30")),
                            Integer.parseInt(p.getProperty("transferShare", "30")),
                            Integer.parseInt(p.getProperty("loanShare", "10"))))
                    .build();
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new IOException(
                    "This scenario is incomplete, invalid or uses an unsupported version.", exception);
        }
    }
}
