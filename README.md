# Malatium

**Alloy, but you can see what almost worked.**

When a command is UNSAT, Malatium looks for a near miss in the same scope.
It shows an instance and a minimal set of constraints you’d have to relax
to make it possible. This works for static commands with a single scope.

## Install

[Download Malatium.zip](https://github.com/sidprasad/malatium/releases/latest/download/Malatium.zip)
and unzip it. Malatium runs alongside any existing Alloy installation.
For an offline demo, open `dist/storage-demo.html` in your browser. No Java required.

For the Analyzer, install [Java 17 or later](https://adoptium.net/temurin/releases/?version=17)
and run this command from the extracted `Malatium` folder. On macOS you can
also double-click `Launch-Alloy.command`.

```sh
java -jar dist/Malatium.jar gui examples/placement.als
```

## Try it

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
./build.sh --ui && ./test.sh && ./package.sh
```

To publish a release, bump `VERSION` on `main`. After the build and tests
pass, GitHub Actions tags the commit (e.g. `v0.1.0`) and publishes `Malatium.zip`.
