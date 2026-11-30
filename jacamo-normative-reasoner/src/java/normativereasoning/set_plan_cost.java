package normativereasoning;
import jason.asSyntax.Plan;
import jason.asSyntax.Term;
import java.util.List;

public class set_plan_cost extends AbstractSetAction {
    @Override
    protected boolean apply(NormativeReasoner reasoner, String planLabel, Term cost, List<Plan> plans) {
        return reasoner.setPlanCost(planLabel, cost, plans);
    }
}