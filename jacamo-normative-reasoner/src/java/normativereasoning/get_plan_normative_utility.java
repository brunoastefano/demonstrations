package normativereasoning;
import jason.asSemantics.Agent;
import jason.asSyntax.Plan;
import java.util.List;

public class get_plan_normative_utility extends AbstractGetPlanMetric {
    @Override
    protected Double compute(NormativeReasoner reasoner, String planLabel, List<Plan> plans, Agent agent) {
        return reasoner.getPlanNormativeUtility(planLabel, plans, agent);
    }
}