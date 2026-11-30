package normativereasoning;
import jason.asSemantics.Agent;
import jason.asSyntax.NumberTerm;
import jason.asSyntax.Plan;
import jason.asSyntax.Term;
import java.util.List;

public class get_objective_gain extends AbstractGetPlanMetric {
    @Override
    protected Double compute(NormativeReasoner reasoner, String objective, List<Plan> plans, Agent agent) {
        Term gain = reasoner.getObjectiveGain(objective);
        if (gain == null || !gain.isNumeric()) return null;
        try {
            return ((NumberTerm) gain).solve();
        } catch (Exception e) {
            return null;
        }
    }
}