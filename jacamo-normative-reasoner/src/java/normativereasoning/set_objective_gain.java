package normativereasoning;
import jason.asSyntax.Plan;
import jason.asSyntax.Term;
import java.util.List;

public class set_objective_gain extends AbstractSetAction {
    @Override
    protected boolean apply(NormativeReasoner reasoner, String objective, Term gain, List<Plan> plans) {
        return reasoner.setObjectiveGain(objective, gain, plans);
    }
}