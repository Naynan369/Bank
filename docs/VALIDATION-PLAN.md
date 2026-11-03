# Empirical validation plan

The simulator's automated tests check that the Java model follows its own rules. To decide whether its waiting-time predictions resemble a real branch, collect observed, anonymized service data and compare it with simulation output. No observed bank data is included in this project, so empirical validation is currently unperformed.

## Minimum observed data

For each visit, record a branch code, date, arrival time, service start time, service end time, transaction category, and whether service was completed or abandoned. Use anonymous visit codes only. Also record the number of active tellers and their scheduled breaks for each period. For financial calibration, obtain category frequencies and amount bands without customer names, account numbers, or balances.

## Calibration and validation

1. Separate data by branch, day type, and time of day. Keep some whole days aside for validation before fitting any parameters.
2. Estimate arrival gaps, service durations, transaction shares, and teller availability from the calibration days. Compare observed distributions with the model's exponential assumptions; change the model if those assumptions are poor.
3. Enter the fitted settings into a saved scenario. Run many random seeds for the same simulated duration and staffing schedule.
4. On the held-out days, compare observed and simulated arrival counts, mean and 95th-percentile wait, queue length, teller utilisation, throughput, and rejection or abandonment rates where modeled. Report the observed value together with the simulation mean and variation across seeds.
5. Explain discrepancies and repeat the comparison after a documented rule change. Do not use held-out days to tune the model and then claim they independently validate it.

The current code has no abandonment or teller-break event, so those observed outcomes cannot yet be compared directly. Financial outputs use teaching assumptions and need separate validation before they are used for operational decisions.
