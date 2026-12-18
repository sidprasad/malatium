# Malatium

**Alloy, but you can see what almost worked.**

When a command is UNSAT, Malatium looks for a near miss in the same scope.
It shows an instance and a minimal set of constraints you’d have to relax
to make it possible. This works for static commands with a single scope.

## Try it

Download and unpack the **Malatium** artifact from a [successful build](https://github.com/sidprasad/malatium/actions/workflows/build.yml).
Open `dist/storage-demo.html` for an offline demo, or launch the Analyzer
with Java 17+.

```sh
java -jar dist/Malatium.jar gui examples/placement.als
```

Run **placement**. Three replicas have to fit on two disks, each of which
can hold only one. Click **Explore counterfactuals**.
The first diagram shows one disk holding two replicas. Malatium pinpoints
[`lone copies`](examples/disks.als#L9) inside the imported `Disk` signature.

Use **Next** and **Previous** to compare counterfactuals. Open **Rules**
to choose constraints that must hold. If the search fails, your choices
stay checked. Select a clause or binding marked with a crosshair to isolate
its evidence in the diagram. Select it again to show everything.

For a live temporal instance, select a state under **Control Panel → Time**.
The evaluator uses that state. **Fork here** keeps the latest trace through
that state and asks Alloy for a different continuation.

## Build from source

With JDK 17+, Node 24, Yarn Classic and Python 3.9+ installed, run

```sh
export CND_REPO="$PWD/build/copeanddrag"
git clone https://github.com/sidprasad/copeanddrag.git "$CND_REPO"
git -C "$CND_REPO" checkout --detach 7f51f06190db7ed24c651716f1308f72402f6903
yarn --cwd "$CND_REPO" install --frozen-lockfile
./build.sh --ui && ./test.sh --http && ./package.sh
```
