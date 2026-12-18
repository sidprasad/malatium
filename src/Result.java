package org.alloytools.counterfactual;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import edu.mit.csail.sdg.alloy4.*;
import edu.mit.csail.sdg.ast.*;
import edu.mit.csail.sdg.translator.*;

/** Crosses Alloy's normal worker boundary. Capture the solved editor buffers,
 * including unsaved changes and imports. Do not reread the model on a click. */
public record Result(Map<String,String> files, A4Options options, int resolution,
                     int index, String command, String xml, String layout,
                     List<String> core) implements Serializable {
    public static boolean eligible(Command c, Iterable<Sig> sigs) {
        if (c.parent != null || c.formula.hasTemporal()) return false;
        for (CommandScope scope : c.scope)
            if (scope.startingScope != scope.endingScope) return false;
        for (Sig sig : sigs) {
            if (sig.isVariable != null) return false;
            for (Sig.Field f : sig.getFields()) if (f.isVariable != null) return false;
            for (Expr fact : sig.getFacts()) if (fact.hasTemporal()) return false;
        }
        return true;
    }

    public static Result capture(Map<String,String> sources, A4Options opt, int resolution,
                                 int i, Command c, A4Solution solution) {
        String layout = "";
        if (opt.originalFilename.endsWith(".als")) {
            Path sidecar = Path.of(opt.originalFilename.replaceFirst("\\.als$", ".cnd"));
            try {
                if (Files.isRegularFile(sidecar)) layout = Files.readString(sidecar);
            } catch (IOException e) {
                System.err.println("Could not read " + sidecar + ": " + e.getMessage());
            }
        }
        // Other, unrelated editor tabs can be present in the worker map.
        // Keep the map private to the JVM. Only targeted snippets go to CnD.
        List<String> core = new ArrayList<>();
        if (!solution.satisfiable()) {
            for (Pos pos : solution.highLevelCore().a) {
                String src = sources.get(pos.filename);
                if (src != null) core.add(Path.of(pos.filename).getFileName() + ":" + pos.y + "  " + pos.substring(src));
            }
        }
        return new Result(new LinkedHashMap<>(sources), opt.dup(), resolution, i, c.toString(),
            solution.satisfiable() ? xml(solution) : null, layout, core);
    }

    static String xml(A4Solution sol) {
        StringWriter text = new StringWriter();
        sol.writeXML(new PrintWriter(text), List.of(), Map.of());
        return text.toString();
    }

    String diagram(String text) {
        if (layout.isBlank()) return text;
        String spec = layout.replace("&", "&amp;").replace("\"", "&quot;")
            .replace("<", "&lt;").replace(">", "&gt;").replace("\n", "&#10;")
            .replace("\r", "&#13;").replace("\t", "&#9;");
        return text.replace("</alloy>", "<visualizer cnd=\"" + spec + "\"/>\n</alloy>");
    }
}
