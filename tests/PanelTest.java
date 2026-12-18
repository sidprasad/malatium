package edu.mit.csail.sdg.alloy4whole;

import javax.swing.*;
import java.awt.Color;
import org.alloytools.counterfactual.Result;

public class PanelTest {
    public static void check(Result unsat, Result sat) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var pane = new JScrollPane();
            var panel = new SwingLogPanel(pane, "Dialog", 12, Color.WHITE, Color.BLACK, Color.RED, null);
            var callback = new SimpleReporter.SimpleCallback1(null,null,panel,0,"",0);
            callback.callback(new Object[]{"cnd",unsat});
            callback.callback(new Object[]{"cnd",sat});
            var doc = ((JTextPane)pane.getViewport().getView()).getStyledDocument();
            var text = new java.util.ArrayList<String>();
            for (int i=0; i<doc.getLength(); i++) {
                var style = doc.getCharacterElement(i).getAttributes();
                if (javax.swing.text.StyleConstants.getComponent(style) instanceof JLabel label) {
                    assert label.getMouseListeners().length > 0;
                    text.add(label.getText());
                }
            }
            assert text.contains("Explore counterfactuals in Cope and Drag") : text;
            assert text.contains("View in Cope and Drag") : text;
            System.out.println("PASS  Analyzer Swing results panel links");
        });
    }
}
