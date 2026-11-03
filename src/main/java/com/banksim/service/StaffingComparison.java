package com.banksim.service;

import com.banksim.engine.SimulationEngine;
import com.banksim.engine.SimulationEngine.Config;
import com.banksim.engine.SimulationEngine.Metrics;
import java.util.ArrayList;
import java.util.List;

/** Controlled experiment: reuse every generated arrival, amount and duration for all capacities. */
public final class StaffingComparison {
    public record Result(int tellersPerBank, Metrics metrics) {}
    public record Summary(int tellersPerBank, int runs, double meanWait, double minWait,
                          double maxWait, double meanP95Wait, double meanUtilisation,
                          double meanFinishTime, double meanRejected) {}

    public List<Result> compare(Config base) {
        List<Result> results = new ArrayList<>();
        for (int count = 1; count <= 4; count++) {
            results.add(new Result(count, simulate(base, count, base.seed())));
        }
        return List.copyOf(results);
    }

    /** Repeats each staffing level with the same set of seeds and reports the spread. */
    public List<Summary> compareAcrossSeeds(Config base, int runs) {
        if (runs < 2 || runs > 100) throw new IllegalArgumentException("Choose 2–100 runs.");
        List<Summary> results = new ArrayList<>();
        for (int count = 1; count <= 4; count++) {
            double totalWait = 0, minWait = Double.POSITIVE_INFINITY, maxWait = 0;
            double totalP95 = 0, totalUtilisation = 0, totalFinishTime = 0, totalRejected = 0;
            for (int repeat = 0; repeat < runs; repeat++) {
                Metrics metrics = simulate(base, count, base.seed() + repeat);
                totalWait += metrics.averageWait();
                minWait = Math.min(minWait, metrics.averageWait());
                maxWait = Math.max(maxWait, metrics.averageWait());
                totalP95 += metrics.p95Wait();
                totalUtilisation += metrics.utilisation();
                totalFinishTime += metrics.time();
                totalRejected += metrics.rejected();
            }
            results.add(new Summary(count, runs, totalWait / runs, minWait, maxWait,
                    totalP95 / runs, totalUtilisation / runs, totalFinishTime / runs,
                    totalRejected / runs));
        }
        return List.copyOf(results);
    }

    private Metrics simulate(Config base, int count, long seed) {
        Config comparisonConfig = base.toBuilder().tellersPerBank(count).seed(seed).build();
        SimulationEngine run = new SimulationEngine(comparisonConfig);
        run.generateCustomers();
        run.runToCompletion();
        return run.metrics();
    }
}
