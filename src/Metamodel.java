package org.alloytools.counterfactual;

import java.util.*;
import edu.mit.csail.sdg.alloy4.XMLNode;
import edu.mit.csail.sdg.alloy4.Util;

/** Alloy metamodels contain types but no atoms. Make each signature a node,
 * and each field type a tuple over the corresponding nodes, in column order. */
final class Metamodel {
    private static String encodeXML(String value) {
        var text = new StringBuilder();
        Util.encodeXML(text, Objects.requireNonNull(value, "Unknown signature in metamodel"));
        return text.toString();
    }

    static String diagram(XMLNode instance) {
        Map<String,String> labels = new LinkedHashMap<>();
        Set<String> visible = new LinkedHashSet<>();
        Map<String,Set<List<String>>> edges = new LinkedHashMap<>();
        for (XMLNode sig : instance.getChildren("sig")) {
            String id = sig.getAttribute("ID");
            labels.put(id, sig.getAttribute("label").replaceFirst("^this/", ""));
            if (!sig.getAttribute("builtin").equals("yes")) visible.add(id);
        }
        for (XMLNode sig : instance.getChildren("sig")) {
            String id = sig.getAttribute("ID"), parent = sig.getAttribute("parentID");
            if (sig.getAttribute("builtin").equals("yes")) continue;
            if (!parent.isEmpty() && !"univ".equals(labels.get(parent)))
                edges.computeIfAbsent("extends", k -> new LinkedHashSet<>()).add(List.of(id, parent));
            for (XMLNode sup : sig.getChildren("type"))
                edges.computeIfAbsent("in", k -> new LinkedHashSet<>()).add(List.of(id, sup.getAttribute("ID")));
        }
        for (XMLNode field : instance.getChildren("field")) {
            for (XMLNode types : field.getChildren("types")) {
                List<String> tuple = new ArrayList<>();
                for (XMLNode type : types.getChildren("type")) tuple.add(type.getAttribute("ID"));
                if (tuple.isEmpty()) continue;
                // A subset's type may be widened to its primitive ancestor
                // in <types>. parentID still identifies the declaring sig.
                tuple.set(0, field.getAttribute("parentID", tuple.get(0)));
                String label = field.getAttribute("label");
                edges.computeIfAbsent(label, k -> new LinkedHashSet<>()).add(tuple);
            }
        }
        for (var tuples : edges.values()) for (var tuple : tuples) visible.addAll(tuple);
        var xml = new StringBuilder("""
            <alloy><instance command="Metamodel" bitwidth="4" maxseq="4">
            <sig label="univ" ID="0" builtin="yes"/>
            <sig label="Int" ID="1" parentID="0" builtin="yes"/>
            <sig label="seq/Int" ID="2" parentID="1" builtin="yes"/>
            <sig label="String" ID="3" parentID="0" builtin="yes"/>
            <sig label="this/Signature" ID="4" parentID="0">
            """);
        for (String id : visible)
            xml.append("<atom label=\"").append(encodeXML(labels.get(id))).append("\"/>");
        xml.append("</sig>");
        int fieldId = 5;
        for (var entry : edges.entrySet()) {
            // Overloaded field names may have different arities.
            Map<Integer,List<List<String>>> byArity = new TreeMap<>();
            for (var tuple : entry.getValue())
                byArity.computeIfAbsent(tuple.size(), k -> new ArrayList<>()).add(tuple);
            for (var group : byArity.entrySet()) {
                xml.append("<field parentID=\"4\" ID=\"").append(fieldId++)
                    .append("\" label=\"").append(encodeXML(entry.getKey())).append("\">");
                for (var tuple : group.getValue()) {
                    xml.append("<tuple>");
                    for (var id : tuple)
                        xml.append("<atom label=\"").append(encodeXML(labels.get(id))).append("\"/>");
                    xml.append("</tuple>");
                }
                xml.append("<types>").append("<type ID=\"4\"/>".repeat(group.getKey())).append("</types></field>");
            }
        }
        return xml.append("</instance></alloy>").toString();
    }
}
