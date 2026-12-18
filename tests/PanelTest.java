package edu.mit.csail.sdg.alloy4whole;

import javax.swing.*;
import java.awt.Color;
import org.alloytools.counterfactual.Result;

public class PanelTest {
    public static void check(Result unsat, Result sat) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var pane = new JScrollPane();
            var panel = new SwingLogPanel(pane, "Dialog", 12, Color.WHITE, Color.BLACK, Color.RED, null);
            var callback = new SimpleReporter.SimpleCallback1(null,panel,0,"",0);
            callback.callback(new Object[]{"cnd",unsat});
            callback.callback(new Object[]{"S2","Running"});
            callback.callback(new Object[]{"sat",false,-1,"build/sat.xml","CNF: test",1L});
            callback.callback(new Object[]{"cnd",sat,"build/sat.xml",true,false});
            callback.callback(new Object[]{"S2","Checking"});
            callback.callback(new Object[]{"sat",true,-1,"build/check.xml","CNF: test",1L});
            callback.callback(new Object[]{"cnd",sat,"build/check.xml",true,false});
            callback.callback(new Object[]{"S2","Metamodel"});
            callback.callback(new Object[]{"metamodel","build/test-model.xml"});
            var doc = ((JTextPane)pane.getViewport().getView()).getStyledDocument();
            int links = 0;
            for (int i=0; i<doc.getLength(); i++) {
                var style = doc.getCharacterElement(i).getAttributes();
                if (javax.swing.text.StyleConstants.getComponent(style) instanceof JLabel label) {
                    assert label.getMouseListeners().length > 0;
                    links++;
                }
            }
            // One diagnostic link, two per SAT result and one metamodel link.
            assert links == 6 : links;
            System.out.println("PASS  Analyzer Swing results panel links");
        });
    }
}
