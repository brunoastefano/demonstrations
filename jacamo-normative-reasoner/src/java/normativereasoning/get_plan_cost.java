package normativereasoning;
import jason.asSemantics.Agent;
import jason.asSyntax.Plan;
import java.util.List;

public class get_plan_cost extends AbstractGetPlanMetric {
    @Override
    protected Double compute(NormativeReasoner reasoner, String planLabel, List<Plan> plans, Agent agent) {
        return reasoner.getPlanCostValue(planLabel, plans, agent);
    }
}