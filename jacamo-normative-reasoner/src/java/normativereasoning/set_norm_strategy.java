package normativereasoning;

import jason.JasonException;
import jason.asSemantics.Agent;
import jason.asSemantics.TransitionSystem;
import jason.asSemantics.Unifier;
import jason.asSyntax.Atom;
import jason.asSyntax.Term;
import jason.asSemantics.DefaultInternalAction;
import normativereasoning.agent.NormReasonerAg;

public class set_norm_strategy extends DefaultInternalAction {

    @Override
    public int getMinArgs() { return 1; }

    @Override
    public int getMaxArgs() { return 1; }

    @Override
    public Object execute(TransitionSystem ts, Unifier un, Term[] args) throws Exception {
        checkArguments(args);

        Agent ag = ts.getAg();
        if (!(ag instanceof NormReasonerAg normAg)) {
            throw new JasonException(getClass().getName() + " requires a normativereasoning.agent.NormReasonerAg.");
        }

        Term strategyTerm = args[0];
        if (!strategyTerm.isAtom()) {
            throw new JasonException("Argument must be an atom identifying the strategy.");
        }

        String strategyName = ((Atom) strategyTerm).getFunctor();
        NormativeReasoner reasoner = normAg.getNormativeReasoner();

        if (!reasoner.setStrategyByName(strategyName)) {
            throw new JasonException("Unknown normative decision strategy '" + strategyName
                    + "'. Available: " + NormativeReasoner.availableStrategyNames());
        }

        return true;
    }
}