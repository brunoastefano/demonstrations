/* ---------------- Station characteristics (designer input) ---------------- */

station_time(electric_screwdriver, 8).
station_time(pneumatic_screwdriver, 5).

station_time(manual_loading, 9).
station_time(conventional_qc, 7).

base_station_time(automated_loading, 4).
base_station_time(vision_qc, 6).

congestion(0).

// Automated/vision-controlled stations are shared with other agents; under
// high demand a queue forms and their effective time (cost) goes up.
station_time(S, Time) :- base_station_time(S, Base) & congestion(C) & Time = Base + C.

station_cost(S, Cost) :- station_time(S, Cost).

/* ---------------- Initial beliefs / goals ---------------- */

demand(normal).
units_built(0).
switch_demand_after(3).
switch_rush_after(6).

!start.

/* ---------------- Startup ---------------- */

+!start : true <-
    normativereasoning.set_norm_strategy(avoid_prohibitions);
    .print("[startup] decision strategy = avoid_prohibitions");
    !produce_skateboard.

/* ---------------- Production line ---------------- */

+!produce_skateboard : true <-
    !assemble_frame;
    !load_components;
    !assemble_wheels;
    ?units_built(N);
    .print("skateboard #", N, " produced.");
    -+units_built(N+1);
    -electric_screwdriver;
    -pneumatic_screwdriver;
    -automated_loading;
    -manual_loading;
    -vision_qc;
    -conventional_qc;
    .wait(500);
    !produce_skateboard.

-!produce_skateboard[error(E), error_msg(M)] <-
    .print("produce_skateboard FAILED: ", E, " / ", M).

/* Step 1: frame fastening */
@frame_electric [cost(C)] +!assemble_frame : station_cost(electric_screwdriver, C) <-
    .print("-> frame fastening: electric screwdriver bench");
    +electric_screwdriver.

@frame_pneumatic [cost(C)] +!assemble_frame : station_cost(pneumatic_screwdriver, C) <-
    .print("-> frame fastening: pneumatic screwdriver bench (higher energy use)");
    +pneumatic_screwdriver.

/* Step 2: component loading */
@load_manual [cost(C)] +!load_components : station_cost(manual_loading, C) <-
    .print("-> component loading: conventional/manual bench");
    +manual_loading.

@load_auto [cost(C)] +!load_components : station_cost(automated_loading, C) <-
    .print("-> component loading: automated/robotic bench");
    +automated_loading.

/* Step 3: wheel assembly / QC */
@wheels_conventional [cost(C)] +!assemble_wheels : station_cost(conventional_qc, C) <-
    .print("-> wheel assembly: conventional QC bench");
    +conventional_qc.

@wheels_vision [cost(C)] +!assemble_wheels : station_cost(vision_qc, C) <-
    .print("-> wheel assembly: computer-vision QC bench");
    +vision_qc.

/* ---------------- Demand & rush events ---------------- */

+units_built(N) : switch_demand_after(N) <-
    .print("[cycle ", N, "] demand increases -> pneumatic bench no longer prohibited; automated/vision stations get congested");
    -demand(normal);
    +demand(high);
    -congestion(0);
    +congestion(8).

+units_built(N) : switch_rush_after(N) <-
    .print("[cycle ", N, "] cutting time cost -> switching to highest_plan_utility (accepts sanctions on loading/QC to save time)");
    normativereasoning.set_norm_strategy(highest_plan_utility).

+unfulfilled(O) <- .print("Unfulfilled ", O).

{ include("$jacamo/templates/common-cartago.asl") }
{ include("$jacamo/templates/common-moise.asl") }