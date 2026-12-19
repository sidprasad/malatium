# How Malatium produces a counterfactual

When Alloy reports **UNSAT**, there is no instance to edit. Malatium starts
with the requirements it must keep and asks Alloy which other rules it can
add back, in order. A **counterfactual** is a pair $(D,M)$. The correction
$D$ identifies the rules left out. The witness $M$ is an Alloy instance
satisfying the rest at the original scope.

## 1. Turn the command into a list of decisions

For a static command at a single scope, Malatium reparses the original source
snapshot. It separates the resolved query into a fixed background $B$ and
an ordered list of rules $r_1,\ldots,r_n$. With all rules present, we recover
the unsatisfiable query

$$
F = B \land \bigwedge_{i=1}^{n} r_i .
$$

In [placement](examples/placement.als), $B$ fixes exactly three replicas,
exactly two disks and the field declaration `copies: set Replica`. We label
the rules $S$, $U$ and $C$ in search order. The command supplies $S$. The
imported [Disk signature](examples/disks.als) supplies $U$ and $C$.

| Rule | Resolved requirement | Meaning |
| --- | --- | --- |
| $S$ | `all r: Replica \| some copies.r` | Store every replica. |
| $U$ | `all d: Disk \| some d.copies` | Use every disk. |
| $C$ | `all d: Disk \| lone d.copies` | Put at most one replica on each disk. |

[Rule extraction](https://github.com/sidprasad/malatium/blob/v0.1.1/src/NearMiss.java#L37-L127)
splits top-level conjunctions in local facts and the `run` goal, expanding local
parameterless predicates such as `allStored`. It then appends each top-level
clause of each user signature fact, universally quantified over that signature.
Imported top-level facts and declaration constraints stay in $B$. Writing
`copies: lone Replica` moves $C$ into $B$, so the search can no longer drop it.

For a `check`, Malatium fixes the negated assertion in $B$ unless the assertion
is a top-level implication. Then it uses $\neg(P \Rightarrow Q) \equiv P \land \neg Q$,
processes $P$ as candidate rules and fixes $\neg Q$. Dropping a premise can
produce a witness that satisfies the original implication, as in
[`check implied`](examples/check.als#L7-L8).

## 2. Grow a satisfiable query

Let $K$ be the set of rule indices marked **Require**. Start with

$$
H = B \land \bigwedge_{i \in K} r_i .
$$

Let $\operatorname{solve}(G)$ return a witness for $G$ or $\bot$ for UNSAT.
Solve $H$ once. If it is UNSAT, no permitted relaxation works. Given a witness
$M_0$, start in state $(H,\varnothing,M_0)$.

A state $(G,D,M)$ records the current query, dropped indices and witness.
Visit the indices outside $K$ in order. At index $i$, try
$T = \operatorname{solve}(G \land r_i)$.

$$
(G,D,M) \xrightarrow{i}
\begin{cases}
(G \land r_i, D, T) & \text{if } T \ne \bot,\\
(G, D \cup \{i\}, M) & \text{if } T = \bot.
\end{cases}
$$

On success, keep the rule and replace the entire witness. On failure, record
the rule in $D$ and keep the previous witness. After the last rule, return
$(D,M)$.

[`NearMiss.find`](https://github.com/sidprasad/malatium/blob/v0.1.1/src/NearMiss.java#L158-L201)
makes the same decisions in batches. Every prefix of a satisfiable batch is
satisfiable, so a binary search locates the first failing rule. With no rules
marked **Require**, the first search for `placement` makes these calls.

| Query | Result | Decision |
| --- | --- | --- |
| $B$ | SAT | Save an initial witness. |
| $B \land S$ | SAT | Keep $S$ and replace the witness. |
| $B \land S \land U \land C$ | UNSAT | Try the first half of the batch $U,C$. |
| $B \land S \land U$ | SAT | Keep $U$. The preceding failure rules out $C$. |

The result pairs $D=\lbrace C\rbrace$ with the witness from the last row.
In our run, disk 0 held replica 2 and disk 1 held replicas 0 and 1. Malatium
[evaluates the dropped rule](https://github.com/sidprasad/malatium/blob/v0.1.1/src/Evidence.java#L23-L65)
in that witness. Binding `this` to disk 1 makes `lone copies` false. The
viewer can highlight the two `copies` tuples that explain the failure.

**Why minimal?** Each rejected rule was inconsistent with the rules already
kept. Adding more requirements cannot restore consistency. Restoring even
one dropped rule therefore makes the final query UNSAT. Hence $M$ violates
exactly the rules in $D$. This guarantees **inclusion-minimality**. Other
corrections may drop fewer rules.

## 3. Produce the next answer

Keep the same user requirements. For each previous correction $E$, require
at least one rule from $E$ to hold. This gives a new starting query

$$
H' = H \land \bigwedge_{E \in \mathrm{history}}
              \left(\bigvee_{i \in E} r_i\right).
$$

Malatium solves $H'$ to see whether another correction exists. On **Next**,
it restarts step 2 from $H'$.

Each disjunction rules out a previous correction and all its supersets.
Distinct minimal corrections are incomparable under inclusion, so the others
remain available. Every new witness satisfies at least one rule from each
disjunction. Since every dropped rule is false, the retained rules imply
each disjunction. Removing these extra conditions preserves minimality.

For `placement`, dropping $C$ forces the next search to start from $B \land C$.
Now $S$ fails immediately and $U$ succeeds. The second correction is
$\lbrace S\rbrace$. In our run both disks held only replica 2. A third search
would require both $C$ and $S$. Two disks with room for one replica each
cannot store three replicas, so the search ends.

There are $2^6=64$ possible `copies` relations on these labeled atoms.
Of these, 25 satisfy $S \land U$ and 9 satisfy $U \land C$. Malatium returns
**two minimal corrections**, with one witness apiece.
