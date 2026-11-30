package normativereasoning.agent;

import adaptation.NPLAInterpreter;
import adaptation.agent.ANormativeAgentNPL;
import jason.asSemantics.NoOptionException;
import jason.asSemantics.Option;
import normativereasoning.NormativeReasoner;
import adaptation.NormType;
import jason.asSyntax.Literal;
import jason.asSyntax.LogicalFormula;
import jason.asSyntax.LogicalFormula;

import java.util.List;

public class NormReasonerAg extends ANormativeAgentNPL {

    private NormativeReasoner normativeReasoner;

    public NormReasonerAg() {
        this.interpreter = new NPLAInterpreter();
    }

    @Override
    public void loadAS(String asSrc) throws Exception {
        super.loadAS(asSrc);
        normativeReasoner = new NormativeReasoner(getNPLAInterpreter(), NormativeReasoner.AVOID_PROHIBITIONS);
        normativeReasoner.relatePlansToNorms(getPL().getPlans());
    }

    @Override
    public Option selectOption(List<Option> options) throws NoOptionException {
        return normativeReasoner.decide(options, super::selectOption);
    }

    @Override
    public void createdNorm(NormType type, String id, LogicalFormula condition, Literal consequence) {
        super.createdNorm(type, id, condition, consequence);
        normativeReasoner.rebuildPlanRegulations(getPL().getPlans());
    }

    @Override
    public void removedNorm(NormType type, String id, LogicalFormula condition, Literal consequence) {
        super.removedNorm(type, id, condition, consequence);
        normativeReasoner.rebuildPlanRegulations(getPL().getPlans());
    }

    public NormativeReasoner getNormativeReasoner() {
        return normativeReasoner;
    }
}