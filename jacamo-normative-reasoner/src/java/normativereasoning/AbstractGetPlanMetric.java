package normativereasoning;

import jason.JasonException;
import jason.asSemantics.*;
import jason.asSyntax.Literal;
import jason.asSyntax.NumberTermImpl;
import jason.asSyntax.Plan;
import jason.asSyntax.Term;
import normativereasoning.agent.NormReasonerAg;

import java.util.List;

abstract class AbstractGetPlanMetric extends DefaultInternalAction {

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

        Term keyTerm = args[0];
        if (!keyTerm.isLiteral()) {
            throw new JasonException("First argument must be an atom.");
        }
        String key = ((Literal) keyTerm).getFunctor();
        List<Plan> plans = normAg.getPL().getPlans();

        Double value = compute(normAg.getNormativeReasoner(), key, plans, normAg);
        if (value == null) {
            return false;
        }

        return un.unifies(args[1], new NumberTermImpl(value));
    }

    protected abstract Double compute(NormativeReasoner reasoner, String key, List<Plan> plans, Agent agent);}