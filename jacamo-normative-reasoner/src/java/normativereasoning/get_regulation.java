package normativereasoning;

import jason.JasonException;
import jason.asSemantics.*;
import jason.asSyntax.*;
import normativereasoning.agent.NormReasonerAg;

import java.util.List;

public class get_regulation extends DefaultInternalAction {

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

        Term labelTerm = args[0];
        if (!labelTerm.isLiteral()) {
            throw new JasonException("First argument must be a plan label atom.");
        }
        String planLabel = ((Literal) labelTerm).getFunctor();

        List<NormativeReasoner.NormRelation> relations = normAg.getNormativeReasoner().getPlanRegulations(planLabel);

        ListTerm list = new ListTermImpl();
        for (NormativeReasoner.NormRelation relation : relations) {
            Pred relPred = new Pred(relation.modality());
            relPred.addTerm(new Atom(relation.normId()));
            list.add(relPred);
        }

        return un.unifies(args[1], list);
    }
}