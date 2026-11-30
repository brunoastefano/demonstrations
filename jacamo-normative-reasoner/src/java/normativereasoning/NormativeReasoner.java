package normativereasoning;

import adaptation.NPLAInterpreter;
import jason.asSemantics.NoOptionException;
import jason.asSemantics.Option;
import jason.asSemantics.Unifier;
import jason.asSemantics.Agent;
import jason.asSyntax.*;
import npl.INorm;
import npl.ISanctionRule;
import npl.NormInstance;

import java.util.*;
import java.util.function.Function;

public class NormativeReasoner {

    private static final String PROHIBITION_MODALITY = "prohibition";
    private static final String OBLIGATION_MODALITY = "obligation";

    public interface OptionSelector {
        Option select(List<Option> options) throws NoOptionException;
    }

    public interface DecisionStrategy {
        Option select(List<Option> options, Map<NormInstance, List<Option>> implications,
                      OptionSelector fallback, Function<Option, Double> rewardOf) throws NoOptionException;
    }

    /** One norm related to a plan: the modality it regulates the plan under, and the reward it contributes. */
    public record NormRelation(String normId, String modality, double reward) {}

    public static final DecisionStrategy DEFAULT =
            (options, implications, fallback, rewardOf) -> fallback.select(options);

    public static final DecisionStrategy AVOID_PROHIBITIONS =
            (options, implications, fallback, rewardOf) -> {
                Set<Option> prohibited = new HashSet<>();
                for (Map.Entry<NormInstance, List<Option>> entry : implications.entrySet()) {
                    if (PROHIBITION_MODALITY.equals(modalityOf(entry.getKey()))) {
                        prohibited.addAll(entry.getValue());
                    }
                }

                for (Option option : options) {
                    if (!prohibited.contains(option)) {
                        return option;
                    }
                }
                throw new NoOptionException("All options violate an active prohibition.", new Atom("all_options_prohibited"));
            };

    /** Picks the option with the lowest cost(Value) - the plan's execution cost (missing cost = 0). */
    public static final DecisionStrategy LOWEST_COST =
            (options, implications, fallback, rewardOf) -> {
                Option best = null;
                double bestCost = Double.POSITIVE_INFINITY;
                for (Option option : options) {
                    double cost = annotatedNumber(option, "cost", 0.0);
                    if (best == null || cost < bestCost) {
                        best = option;
                        bestCost = cost;
                    }
                }
                return best != null ? best : fallback.select(options);
            };

    /** Picks the option with the highest plan utility = gain(Value) - cost(Value). */
    public static final DecisionStrategy HIGHEST_PLAN_UTILITY =
            (options, implications, fallback, rewardOf) -> {
                Option best = null;
                double bestUtility = Double.NEGATIVE_INFINITY;
                for (Option option : options) {
                    double utility = planUtilityOf(option);
                    if (best == null || utility > bestUtility) {
                        best = option;
                        bestUtility = utility;
                    }
                }
                return best != null ? best : fallback.select(options);
            };

    /** Picks the option with the highest (plan utility + reward); reward recomputed from currently active norms only. */
    public static final DecisionStrategy HIGHEST_NORMATIVE_UTILITY =
            (options, implications, fallback, rewardOf) -> {
                Option best = null;
                double bestScore = Double.NEGATIVE_INFINITY;
                for (Option option : options) {
                    double score = planUtilityOf(option) + rewardOf.apply(option);
                    if (best == null || score > bestScore) {
                        best = option;
                        bestScore = score;
                    }
                }
                return best != null ? best : fallback.select(options);
            };

    /** Picks the option with the highest reward, recomputed from currently active norms only. */
    public static final DecisionStrategy HIGHEST_REWARD =
            (options, implications, fallback, rewardOf) -> {
                Option best = null;
                double bestReward = Double.NEGATIVE_INFINITY;
                for (Option option : options) {
                    double reward = rewardOf.apply(option);
                    if (best == null || reward > bestReward) {
                        best = option;
                        bestReward = reward;
                    }
                }
                return best != null ? best : fallback.select(options);
            };

    /** Picks the option implicated by the fewest currently-active prohibitions; ties go to the first option. */
    public static final DecisionStrategy HIGHEST_NORM_COMPLIANCE =
            (options, implications, fallback, rewardOf) -> {
                Map<Option, Long> violationCounts = new HashMap<>();
                for (Map.Entry<NormInstance, List<Option>> entry : implications.entrySet()) {
                    if (!PROHIBITION_MODALITY.equals(modalityOf(entry.getKey()))) continue;
                    for (Option option : entry.getValue()) {
                        violationCounts.merge(option, 1L, Long::sum);
                    }
                }

                Option best = null;
                long bestCount = Long.MAX_VALUE;
                for (Option option : options) {
                    long count = violationCounts.getOrDefault(option, 0L);
                    if (best == null || count < bestCount) {
                        best = option;
                        bestCount = count;
                    }
                }
                return best != null ? best : fallback.select(options);
            };

    private static final Map<String, DecisionStrategy> STRATEGIES = Map.of(
            "default", DEFAULT,
            "avoid_prohibitions", AVOID_PROHIBITIONS,
            "highest_norm_compliance", HIGHEST_NORM_COMPLIANCE,
            "lowest_cost", LOWEST_COST,
            "highest_plan_utility", HIGHEST_PLAN_UTILITY,
            "highest_normative_utility", HIGHEST_NORMATIVE_UTILITY,
            "highest_reward", HIGHEST_REWARD
    );

    private final NPLAInterpreter interpreter;
    private DecisionStrategy strategy;

    private final Map<String, Term> objectiveGains = new HashMap<>();
    private final Map<String, List<NormRelation>> planRegulations = new HashMap<>();

    public NormativeReasoner(NPLAInterpreter interpreter) {
        this(interpreter, DEFAULT);
    }

    public NormativeReasoner(NPLAInterpreter interpreter, DecisionStrategy strategy) {
        this.interpreter = interpreter;
        this.strategy = strategy;
    }

    public void setStrategy(DecisionStrategy strategy) {
        this.strategy = strategy;
    }

    public boolean setStrategyByName(String name) {
        DecisionStrategy found = STRATEGIES.get(name);
        if (found == null) return false;
        this.strategy = found;
        return true;
    }

    public static Set<String> availableStrategyNames() {
        return STRATEGIES.keySet();
    }

    public Option decide(List<Option> options, OptionSelector fallback) throws NoOptionException {
        Map<NormInstance, List<Option>> implications = findImplicatedOptions(options);
        Function<Option, Double> rewardOf = this::dynamicRewardOf;
        return strategy.select(options, implications, fallback, rewardOf);
    }

    // ---------------- norm <-> plan relation ----------------

    /** Annotates every plan whose trigger or body actions are regulated by a known norm, and tags its reward. */
    public void relatePlansToNorms(List<Plan> plans) {
        for (Map.Entry<String, INorm> entry : interpreter.getRegulativeNorms().entrySet()) {
            String normId = entry.getKey();
            INorm norm = entry.getValue();
            String normConsequence = norm.getConsequence().getTerm(2).toString();
            String modality = modalityOf(norm);
            double reward = rewardForNorm(norm, modality);   // modality now passed in

            for (Plan plan : plans) {
                relatePlanToNorm(plan, modality, normId, normConsequence, reward);
            }
        }
    }

    private void relatePlanToNorm(Plan plan, String modality, String normId, String normConsequence, double reward) {
        Trigger trigger = plan.getTrigger();
        boolean isGoalAddition = trigger.isAchvGoal() && trigger.getOperator() == Trigger.TEOperator.add;

        if (isGoalAddition && normConsequence.equals(trigger.getLiteral().getFunctor())) {
            if (annotatePlanLabel(plan, modality, normId)) {
                recordPlanRegulation(plan, normId, modality, reward);
            }
        }
        annotatePlanBodyActions(plan, modality, normId, normConsequence, reward);
    }

    private static final Set<PlanBody.BodyType> ACTION_LIKE_BODY_TYPES = Set.of(
            PlanBody.BodyType.action,
            PlanBody.BodyType.internalAction,
            PlanBody.BodyType.achieve,
            PlanBody.BodyType.achieveNF,
            PlanBody.BodyType.addBel,
            PlanBody.BodyType.addBelNewFocus,
            PlanBody.BodyType.addBelBegin,
            PlanBody.BodyType.addBelEnd,
            PlanBody.BodyType.delAddBel   // -+bel: net effect is still an assertion
    );

    private void annotatePlanBodyActions(Plan plan, String modality, String normId, String normConsequence, double reward) {
        PlanBody body = plan.getBody();
        while (body != null) {
            Term bodyTerm = body.getBodyTerm();
            if (ACTION_LIKE_BODY_TYPES.contains(body.getBodyType())
                    && bodyTerm instanceof Literal bodyLiteral
                    && normConsequence.equals(bodyLiteral.getFunctor())) {
                if (annotatePlanLabel(plan, modality, normId)) {
                    recordPlanRegulation(plan, normId, modality, reward);
                }
                return;
            }
            body = body.getBodyNext();
        }
    }

    private boolean annotatePlanLabel(Plan plan, String modality, String normId) {
        if (plan.getLabel() == null) return false;

        Pred label = (Pred) plan.getLabel();
        Pred existingAnnot = findAnnotation(label, modality);

        if (existingAnnot == null) {
            Pred modalityPred = new Pred(modality);
            modalityPred.addTerm(new Atom(normId));
            label.addAnnot(modalityPred);
            return true;
        }

        boolean alreadyExists = existingAnnot.getTerms().stream().anyMatch(t -> t.toString().equals(normId));
        if (!alreadyExists) {
            existingAnnot.addTerm(new Atom(normId));
            return true;
        }
        return false;
    }

    private void recordPlanRegulation(Plan plan, String normId, String modality, double reward) {
        if (plan.getLabel() == null) return;

        Pred label = (Pred) plan.getLabel();
        String planLabel = label.getFunctor();

        planRegulations.computeIfAbsent(planLabel, k -> new ArrayList<>())
                .add(new NormRelation(normId, modality, reward));

        double total = planRegulations.get(planLabel).stream().mapToDouble(NormRelation::reward).sum();
        setPlanAnnotationValue(plan, "reward", new NumberTermImpl(total));
    }

    public void rebuildPlanRegulations(List<Plan> plans) {
        for (Plan plan : plans) {
            clearPlanRegulation(plan);
        }
        planRegulations.clear();
        relatePlansToNorms(plans);
    }

    private void clearPlanRegulation(Plan plan) {
        if (plan.getLabel() == null) return;

        Pred label = (Pred) plan.getLabel();
        List<NormRelation> relations = planRegulations.get(label.getFunctor());

        if (relations != null) {
            Set<String> modalities = new HashSet<>();
            for (NormRelation relation : relations) {
                modalities.add(relation.modality());
            }
            for (String modality : modalities) {
                Pred modalityAnnot = findAnnotation(label, modality);
                if (modalityAnnot != null) {
                    label.getAnnots().remove(modalityAnnot);
                }
            }
        }

        Pred rewardAnnot = findAnnotation(label, "reward");
        if (rewardAnnot != null) {
            label.getAnnots().remove(rewardAnnot);
        }
    }

    // ---------------- reward / sanctions ----------------

    /** Obligations contribute only their fulfilled-sanction amount (positive); prohibitions only their
     *  unfulfilled-sanction amount (negative). Fulfilling a prohibition or failing an obligation isn't
     *  something the agent's choice of plan directly causes, so neither contributes a reward. */
    private double rewardForNorm(INorm norm, String modality) {
        if (OBLIGATION_MODALITY.equals(modality)) {
            Double fulfilled = sanctionAmount(norm.ifFulfilledSanction());
            return fulfilled != null ? fulfilled : 0.0;
        }
        if (PROHIBITION_MODALITY.equals(modality)) {
            Double unfulfilled = sanctionAmount(norm.ifUnfulfilledSanction());
            return unfulfilled != null ? -unfulfilled : 0.0;
        }
        return 0.0;
    }

    private Double sanctionAmount(List<Literal> sanctionCalls) {
        if (sanctionCalls == null || sanctionCalls.isEmpty()) return null;

        double total = 0;
        boolean found = false;

        for (Literal sanctionCall : sanctionCalls) {
            for (ISanctionRule rule : interpreter.getSanctionRules().values()) {
                Unifier un = new Unifier();
                if (!un.unifies(sanctionCall, rule.getTrigger())) continue;

                Literal consequence = (Literal) rule.getConsequence().capply(un);
                Double amount = extractSanctionAmount(consequence);
                if (amount != null) {
                    total += amount;
                    found = true;
                }
                break;
            }
        }
        return found ? total : null;
    }

    /** Finds the first single-argument numeric compound inside a sanction consequence, e.g. fine(5) or bonus(10). */
    private Double extractSanctionAmount(Literal sanctionConsequence) {
        for (Term t : sanctionConsequence.getTerms()) {
            if (t instanceof Literal inner && inner.getArity() == 1) {
                Term valueTerm = inner.getTerm(0);
                if (valueTerm.isNumeric()) {
                    try {
                        return ((NumberTerm) valueTerm).solve();
                    } catch (Exception e) {
                        return null;
                    }
                }
            }
        }
        return null;
    }

    /** Sums the reward of only the norms related to this plan that are currently active. */
    private double dynamicRewardOf(String planLabel) {
        List<NormRelation> relations = planRegulations.get(planLabel);
        if (relations == null || relations.isEmpty()) return 0.0;

        Set<String> activeNormIds = new HashSet<>();
        for (NormInstance ni : interpreter.getActive()) {
            activeNormIds.add(ni.getNorm().getId());
        }

        double total = 0.0;
        for (NormRelation relation : relations) {
            if (activeNormIds.contains(relation.normId())) {
                total += relation.reward();
            }
        }
        return total;
    }

    private double dynamicRewardOf(Option option) {
        Literal label = option.getPlan().getLabel();
        if (!(label instanceof Pred pred)) return 0.0;
        return dynamicRewardOf(pred.getFunctor());
    }

    public List<NormRelation> getPlanRegulations(String planLabel) {
        return List.copyOf(planRegulations.getOrDefault(planLabel, List.of()));
    }

    // ---------------- objective gain ----------------

    /** Stores the gain for an objective and tags every plan triggered by that objective with gain(Value). */
    public boolean setObjectiveGain(String objective, Term gain, List<Plan> plans) {
        objectiveGains.put(objective, gain.clone());

        for (Plan plan : plans) {
            if (objective.equals(plan.getTrigger().getLiteral().getFunctor())) {
                setPlanAnnotationValue(plan, "gain", gain);
            }
        }
        return true;
    }

    public Term getObjectiveGain(String objective) {
        return objectiveGains.get(objective);
    }

    // ---------------- plan execution cost ----------------

    /** Updates the execution cost of the plan with the given label. Returns false if no such plan exists. */
    public boolean setPlanCost(String planLabel, Term cost, List<Plan> plans) {
        Plan target = findPlanByLabel(planLabel, plans);
        if (target == null) return false;

        setPlanAnnotationValue(target, "cost", cost);
        return true;
    }

    public Double getPlanCostValue(String planLabel, List<Plan> plans, Agent agent) {
        Plan plan = findPlanByLabel(planLabel, plans);
        if (plan == null) return null;
        return resolveNumericAnnotation(plan, "cost", agent);
    }

    // ---------------- derived plan metrics ----------------

    public Double getPlanUtility(String planLabel, List<Plan> plans, Agent agent) {
        Plan plan = findPlanByLabel(planLabel, plans);
        if (plan == null) return null;

        Double gain = resolveNumericAnnotation(plan, "gain", agent);
        Double cost = resolveNumericAnnotation(plan, "cost", agent);
        return (gain != null ? gain : 0.0) - (cost != null ? cost : 0.0);
    }

    public Double getPlanNormativeUtility(String planLabel, List<Plan> plans, Agent agent) {
        Double utility = getPlanUtility(planLabel, plans, agent);
        if (utility == null) return null;
        return utility + dynamicRewardOf(planLabel);
    }

    public Double getPlanReward(String planLabel, List<Plan> plans) {
        Plan plan = findPlanByLabel(planLabel, plans);
        if (plan == null) return null;
        return dynamicRewardOf(planLabel);
    }

    private static double planUtilityOf(Option option) {
        return annotatedNumber(option, "gain", 0.0) - annotatedNumber(option, "cost", 0.0);
    }

    // ---------------- shared helpers ----------------

    private Plan findPlanByLabel(String planLabel, List<Plan> plans) {
        for (Plan plan : plans) {
            if (plan.getLabel() != null && planLabel.equals(plan.getLabel().getFunctor())) {
                return plan;
            }
        }
        return null;
    }

    private void setPlanAnnotationValue(Plan plan, String annotName, Term value) {
        if (plan.getLabel() == null) return;

        Pred label = (Pred) plan.getLabel();
        Pred existing = findAnnotation(label, annotName);
        if (existing != null) {
            label.getAnnots().remove(existing);
        }

        Pred pred = new Pred(annotName);
        pred.addTerm(value.clone());
        label.addAnnot(pred);
    }

    private static Pred findAnnotation(Pred label, String annotName) {
        ListTerm annots = label.getAnnots();
        if (annots == null) return null;
        for (Term t : annots) {
            if (t instanceof Pred p && p.getFunctor().equals(annotName)) {
                return p;
            }
        }
        return null;
    }

    private static double annotatedNumber(Option option, String annotName, double defaultValue) {
        Literal label = option.getPlan().getLabel();
        if (!(label instanceof Pred pred)) return defaultValue;

        Pred annot = findAnnotation(pred, annotName);
        if (annot == null || annot.getTerms().isEmpty()) return defaultValue;

        Term valueTerm = annot.getTerms().get(0).capply(option.getUnifier());
        return numericValueOf(valueTerm, defaultValue);
    }

    private static double annotatedNumber(Literal label, String annotName, double defaultValue) {
        if (!(label instanceof Pred pred)) return defaultValue;

        Pred annot = findAnnotation(pred, annotName);
        if (annot == null || annot.getTerms().isEmpty()) return defaultValue;

        return numericValueOf(annot.getTerms().get(0), defaultValue);
    }

    private static double numericValueOf(Term valueTerm, double defaultValue) {
        if (!valueTerm.isNumeric()) return defaultValue;
        try {
            return ((NumberTerm) valueTerm).solve();
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private static Double numericValueOrNull(Term valueTerm) {
        if (!valueTerm.isNumeric()) return null;
        try {
            return ((NumberTerm) valueTerm).solve();
        } catch (Exception e) {
            return null;
        }
    }

    private Double resolveNumericAnnotation(Plan plan, String annotName, Agent agent) {
        if (!(plan.getLabel() instanceof Pred pred)) return null;

        Pred annot = findAnnotation(pred, annotName);
        if (annot == null || annot.getTerms().isEmpty()) return null;

        Term valueTerm = annot.getTerms().get(0);

        Double ground = numericValueOrNull(valueTerm);
        if (ground != null) return ground;   // already a concrete number (set_plan_cost, or a plain @label[cost(5)])

        LogicalFormula context = plan.getContext();
        if (context == null) return null;    // no context to resolve the variable against

        Unifier un = new Unifier();
        Iterator<Unifier> solutions = context.logicalConsequence(agent, un);
        if (solutions != null && solutions.hasNext()) {
            return numericValueOrNull(valueTerm.capply(solutions.next()));
        }
        return null;   // context doesn't currently hold - genuinely unknown right now
    }

    private static String modalityOf(INorm norm) {
        return norm.getConsequence().getFunctor().toLowerCase();
    }

    private static String modalityOf(NormInstance normInstance) {
        return modalityOf(normInstance.getNorm());
    }

    private Map<NormInstance, List<Option>> findImplicatedOptions(List<Option> options) {
        Map<NormInstance, List<Option>> implicated = new LinkedHashMap<>();

        for (NormInstance normInstance : interpreter.getActive()) {
            String normId = normInstance.getNorm().getId();
            String modality = modalityOf(normInstance);

            List<Option> matches = new ArrayList<>();
            for (Option option : options) {
                if (isRegulatedBy(option.getPlan().getLabel(), modality, normId)) {
                    matches.add(option);
                }
            }
            if (!matches.isEmpty()) {
                implicated.put(normInstance, matches);
            }
        }
        return implicated;
    }

    private boolean isRegulatedBy(Literal label, String modality, String normId) {
        if (!(label instanceof Pred pred)) return false;
        Pred annot = findAnnotation(pred, modality);
        if (annot == null) return false;
        return annot.getTerms().stream().anyMatch(t -> t.toString().equals(normId));
    }
}