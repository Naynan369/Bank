package com.banksim.service;

import com.banksim.engine.SimulationEngine;
import com.banksim.engine.SimulationEngine.Config;
import com.banksim.engine.SimulationEngine.Metrics;
import java.util.ArrayList;
import java.util.List;

/** Controlled experiment: reuse every generated arrival, amount and duration for all capacities. */
public final class StaffingComparison {
    public record Result(int tellersPerBank, Metrics metrics) {}

    public List<Result> compare(Config base) {
        List<Result> results = new ArrayList<>();
        for (int count = 1; count <= 4; count++) {
            Config comparisonConfig = new Config(
                    count,
                    base.meanInterarrival(),
                    base.meanService(),
                    base.customers(),
                    base.seed(),
                    base.openingBalance(),
                    base.queueMode(),
                    base.branchesPerBank(),
                    base.annualLoanInterestRate(),
                    base.tellerCostPerHour());
            SimulationEngine run = new SimulationEngine(comparisonConfig);
            run.generateCustomers();
            run.runToCompletion();
            results.add(new Result(count, run.metrics()));
        }
        return List.copyOf(results);
    }
}
