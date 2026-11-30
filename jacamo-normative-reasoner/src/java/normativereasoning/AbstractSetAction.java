package normativereasoning;

import jason.JasonException;
import jason.asSemantics.*;
import jason.asSyntax.Literal;
import jason.asSyntax.Plan;
import jason.asSyntax.Term;
import normativereasoning.agent.NormReasonerAg;

import java.util.List;

abstract class AbstractSetAction extends DefaultInternalAction {

    @Override
    public int getMinArgs() { return 2; }

    @Override
    public int getMaxArgs() { return 2; }

    @Override
    public Object execute(TransitionSystem ts, Unifier un, Term[] args) throws Exception {
        checkArguments(args);

        Agent ag = ts.getAg();
        if (!(ag instanceof NormReasonerAg normAg)) {
            throw new JasonException(getClass().getName() + " requires a NormReasonerAg.");
        }

        Term targetTerm = args[0];
        if (!targetTerm.isLiteral()) {
            throw new JasonException("First argument must be an atom.");
        }
        String target = ((Literal) targetTerm).getFunctor();
        Term value = args[1];

        List<Plan> plans = normAg.getPL().getPlans();
        boolean applied = apply(normAg.getNormativeReasoner(), target, value, plans);

        if (!applied) {
            throw new JasonException(getClass().getName() + ": no match for '" + target + "'.");
        }
        return true;
    }

    protected abstract boolean apply(NormativeReasoner reasoner, String target, Term value, List<Plan> plans);
}