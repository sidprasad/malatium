# Malatium

Malatium is a fork of [the Alloy Analyzer](https://github.com/AlloyTools/org.alloytools.alloy) that has extra support for debugging unsatisfiable/inconsistent specifications.

- For an UNSAT static command at a single scope, Malatium searches for a near miss.
It shows a minimal set of rules to relax and an instance satisfying the rest.
[How Malatium produces a counterfactual](SEMANTICS.md) walks through the search
on the placement example.

- Malatium uses [Cope and Drag](https://github.com/sidprasad/copeanddrag) instead of Alloy’s default visualizer. Visualizations open in your browser.

## Install and run

Malatium runs alongside Alloy and includes Cope and Drag.
You’ll need [Java 17 or later](https://adoptium.net/temurin/releases/?version=17).
If you already extracted `Malatium.zip`, you can [run it directly](#run-from-the-zip).

### macOS and Linux

#### Install and open Malatium

1. Open Terminal. On a Mac, press Command–Space, type `Terminal`, and press Return.
2. Copy the **entire block** below, paste it into Terminal, and press Return.
   This works from any folder in Bash or Zsh.

```sh
(
  installer=$(curl -fsSL --retry 2 https://github.com/sidprasad/malatium/releases/latest/download/install.sh) &&
  bash -c "${installer:?The installer download was empty. Please try again.}" &&
  "$HOME/.local/bin/malatium"
)
```

Wait for **Installed Malatium** followed by a version number. The download
is about 24 MB and can take a few minutes. The Analyzer should open with a
blank editor. Leave Terminal open while you use it.

- **No “Installed Malatium” message?** Save the first error Terminal printed.
  Try the whole block again or [run from the ZIP](#run-from-the-zip).
- **“Malatium needs Java 17 or later”?** Install [Java](https://adoptium.net/temurin/releases/?version=17),
  then use the command below to reopen Malatium.

#### Open Malatium after installation

Copy this command exactly, including `$HOME` and the dot before `local`.
Terminal fills in your home folder.

```sh
"$HOME/.local/bin/malatium"
```

If you see **no such file or directory** for this command, go back to
[Install and open Malatium](#install-and-open-malatium). Changing the path
won’t create the missing launcher.

To open a model directly, replace the quoted example with your file’s path.

```sh
"$HOME/.local/bin/malatium" "path/to/my model.als"
```

To check the installed version, run `"$HOME/.local/bin/malatium" --version`.
To update, repeat the install block. The installer verifies the ZIP’s SHA-256
checksum and installs under `$HOME/.local/share/malatium` without changing
your shell settings.

### Run from the ZIP

On Windows, or if you prefer a manual download on macOS or Linux,
[download Malatium.zip](https://github.com/sidprasad/malatium/releases/latest/download/Malatium.zip)
and extract it. This option runs from the extracted folder and leaves
`.local/bin` untouched.

On macOS you can double-click `Launch-Alloy.command` in the extracted folder.
On any platform, open a terminal in the `Malatium` folder that contains
`dist` and `examples` and run

```sh
java -jar dist/Malatium.jar gui
```

To open the included placement example, run

```sh
java -jar dist/Malatium.jar gui examples/placement.als
```

In the Analyzer, open the **Execute** menu and choose a `run` or `check` command.

## Why Malatium?

Because I am a huge nerd. Malatium is an **alloy** that lets people see counterfactuals
in [the Cosmere](https://coppermind.net/wiki/Malatium). 


## Build from source

With JDK 17+ and Python 3.9+ installed, run

```sh
./build.sh && ./test.sh && ./package.sh
```

To run your local build, use `java -jar dist/Malatium.jar gui` from the
repository root. Building from source does not install the launcher.

Each build checks the [latest Cope and Drag release](https://github.com/sidprasad/copeanddrag/releases/latest)
and verifies `sterling-alloy.zip` against its published SHA-256 checksum.
The bundled viewer version is recorded in `web/version.json` inside the JAR.

To publish a release, bump `VERSION` on `main`. After the build and tests
pass, GitHub Actions tags the commit (e.g. `v0.1.0`) and publishes `Malatium.zip`, its checksum, and `install.sh`.
