package org.alloytools.counterfactual;

import edu.mit.csail.sdg.alloy4.*;
import edu.mit.csail.sdg.ast.*;
import edu.mit.csail.sdg.translator.*;
import java.util.*;

/** Recover evidence from the actual witness. Never turn a derived tuple into a field edge. */
final class Evidence {
    private final NearMiss model;
    private final A4Solution solution;
    private final Map<String,Expr> atoms = new HashMap<>();
    record Binding(String variable, String atom) {}
    record Case(List<Binding> bindings, List<Map<String,Object>> evaluations) {}
    record Violation(NearMiss.Formula formula, List<Case> cases) {}

    Evidence(NearMiss model, A4Solution solution) {
        this.model = model;
        this.solution = solution;
        for (ExprVar atom : solution.getAllAtoms()) atoms.put(atom.label, atom);
    }

    Violation explain(NearMiss.Rule rule) {
        List<Case> cases = new ArrayList<>();
        try {
            Expr x = rule.expr().deNOP();
            if (x instanceof ExprQt q && q.op == ExprQt.Op.ALL) {
                // A comprehension finds exactly the assignments for which the
                // universally quantified body is false, respecting disjointness.
                Expr failures = ExprQt.Op.COMPREHENSION.make(q.pos, null, q.decls, q.sub.not());
                if (failures.errors.isEmpty() && solution.eval(failures) instanceof A4TupleSet rows) {
                    for (A4Tuple row : rows) {
                        if (row.arity() != q.count()) continue;
                        List<Binding> bindings = new ArrayList<>();
                        Map<ExprVar,Expr> env = new LinkedHashMap<>();
                        for (int j = 0; j < row.arity(); j++) {
                            String name = row.atom(j);
                            Expr value = atoms.get(name);
                            if (value == null && name.matches("-?[0-9]+"))
                                value = ExprConstant.makeNUMBER(Integer.parseInt(name));
                            if (value != null) env.put(q.get(j), value);
                            bindings.add(new Binding(q.get(j).label, name));
                        }
                        cases.add(new Case(bindings, env.size() == q.count()
                            ? observe(q.sub, env) : List.of()));
                    }
                }
            } else cases.add(new Case(List.of(), observe(rule.expr(), Map.of())));
        } catch (RuntimeException unsupported) {
            // Higher-order binders and some Kodkod translations cannot be evaluated.
            // The correction and its source location are still independently known.
        }
        return new Violation(rule.formula(), cases);
    }

    private Object eval(Expr expr, Map<ExprVar,Expr> env) throws Err {
        for (var binding : env.entrySet())
            expr = ExprLet.make(null, binding.getKey(), binding.getValue(), expr);
        return solution.eval(expr);
    }

    private List<Map<String,Object>> observe(Expr expr, Map<ExprVar,Expr> env) throws Err {
        Expr x = expr.deNOP();
        if (x instanceof ExprUnary u && switch (u.op) {
            case ONE, LONE, NO, SOME -> true;
            default -> false;
        }) {
            var value = value(u.sub, env);
            value.put("multiplicity", u.op.toString());
            return List.of(value);
        }
        if (x instanceof ExprBinary b) {
            if (b.op == ExprBinary.Op.IMPLIES && Boolean.TRUE.equals(eval(b.left, env)))
                return observe(b.right, env);
            return List.of(value(b.left, env), value(b.right, env));
        }
        if (x instanceof ExprList l && l.op == ExprList.Op.AND) {
            for (Expr part : l.args)
                if (Boolean.FALSE.equals(eval(part, env))) return observe(part, env);
        }
        return List.of(value(expr, env));
    }

    private static List<String> row(A4Tuple t) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < t.arity(); i++) out.add(t.atom(i));
        return out;
    }

    private Map<String,Object> value(Expr expr, Map<ExprVar,Expr> env) throws Err {
        var result = new LinkedHashMap<String,Object>();
        result.put("expression", model.text(expr));
        Object evaluated = eval(expr, env);
        if (!(evaluated instanceof A4TupleSet set)) {
            result.put("value", evaluated);
            return result;
        }
        List<List<String>> rows = new ArrayList<>();
        for (A4Tuple tuple : set) rows.add(row(tuple));
        result.put("value", rows);
        Expr x = expr.deNOP();
        if (x instanceof Sig.Field f) {
            result.put("relation", f.label);
            result.put("tuples", rows);
        } else if (x instanceof ExprBinary b && b.op == ExprBinary.Op.JOIN) {
            boolean prefix = b.right.deNOP() instanceof Sig.Field;
            Expr field = (prefix ? b.right : b.left).deNOP();
            Expr key = prefix ? b.left : b.right;
            if (field instanceof Sig.Field f && eval(key, env) instanceof A4TupleSet keys
                && keys.arity() == 1 && keys.size() == 1) {
                String atom = keys.iterator().next().atom(0);
                List<List<String>> tuples = new ArrayList<>();
                for (List<String> r : rows) {
                    List<String> tuple = new ArrayList<>(r);
                    tuple.add(prefix ? 0 : tuple.size(), atom);
                    tuples.add(tuple);
                }
                result.put("relation", f.label);
                result.put("tuples", tuples);
            }
        }
        return result;
    }
}
