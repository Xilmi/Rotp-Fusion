/*
 * Copyright 2015-2020 Ray Fowler
 *
 * Licensed under the GNU General Public License, Version 3 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.gnu.org/licenses/gpl-3.0.html
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package rotp.ui.races;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.Rectangle;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.event.MouseMotionListener;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JLayeredPane;
import javax.swing.border.Border;

import rotp.Rotp;
import rotp.model.Sprite;
import rotp.model.empires.Empire;
import rotp.model.galaxy.Location;
import rotp.model.galaxy.Nebula;
import rotp.model.galaxy.StarSystem;
import rotp.ui.BasePanel;
import rotp.ui.RotPUI;
import rotp.ui.UserPreferences;
import rotp.ui.main.GalaxyMapPanel;
import rotp.ui.main.MainUI;
import rotp.ui.main.SystemPanel;
import rotp.ui.map.IMapHandler;
import rotp.ui.sprites.ZoomInWidgetSprite;
import rotp.ui.sprites.ZoomOutWidgetSprite;

// Shows an overview of a single empire's territory: the galaxy map with a
// colored halo drawn around that empire's systems, matching the halo the
// main map draws for the player's own territory.
// Depending on the Empire View option, the map is drawn either from the player's
// knowledge (only systems the player knows belong to that empire are framed and
// haloed) or from the viewed empire's own point of view.
public final class EmpireViewUI extends BasePanel implements MouseListener {
    private static final long serialVersionUID = 1L;

    private GalaxyMapPane mapPane;
    private GalaxyMapPanel map;
    private ExitButtonPanel buttonsPanel;
    private final JLayeredPane layers = new JLayeredPane();
    private final List<Sprite> controls = new ArrayList<>();
    private Empire empire;

    @Override
    public boolean drawMemory()    { return true; }

    public void init(int empId) {
        // reset map every time we open, since a different empire may be targeted
        removeSessionVar("EMPIREVIEWUI_MAP_INITIALIZED");
        RotPUI.instance().mainUI().saveMapState();
        empire = galaxy().empire(empId);
        mapPane.checkMapInitialized();
        map.setScale(20);
        float[] b = knownBounds();
        map.centerX(avg(b[0], b[1]));
        map.centerY(avg(b[2], b[3]));
        map.maxZoomOut(1.2f, 1.2f);
    }
    // whose knowledge the map is drawn from
    private Empire viewpoint() {
        return options().empireViewOwnKnowledge() ? empire : player();
    }
    // {minX, maxX, minY, maxY} of the systems the viewpoint empire knows belong to
    // the viewed empire; the whole galaxy if none are known
    private float[] knownBounds() {
        List<StarSystem> systems = viewpoint().systemsForCivNoSpy(empire.id);
        if (systems.isEmpty())
            return new float[] {0, galaxy().width(), 0, galaxy().height()};
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (StarSystem sys: systems) {
            minX = min(minX, sys.x());
            maxX = max(maxX, sys.x());
            minY = min(minY, sys.y());
            maxY = max(maxY, sys.y());
        }
        return new float[] {minX, maxX, minY, maxY};
    }
    public void exit() {
        softClick();
        RotPUI.instance().mainUI().restoreMapState();
        disableGlassPane();
    }
    public EmpireViewUI() {
        setBackground(Color.black);
        setOpaque(true);
        controls.add(new ZoomOutWidgetSprite(10,60,30,30));
        controls.add(new ZoomInWidgetSprite(10,25,30,30));
        initModel();
    }
    private void initModel() {
        mapPane = new GalaxyMapPane();
        setLayout(new BorderLayout());
        add(mapPane, BorderLayout.CENTER);
        addMouseListener(this);
    }
    @Override
    public void keyPressed(KeyEvent e) {
        switch (e.getKeyCode()) {
            case KeyEvent.VK_E:
            case KeyEvent.VK_ESCAPE:
                exit();
                return;
            case KeyEvent.VK_L:
                if (e.isAltDown())
                    debugReloadLabels(this);
                return;
            case KeyEvent.VK_EQUALS:
                if (e.isShiftDown())
                    map.adjustZoom(-1);
                break;
            case KeyEvent.VK_MINUS:
                map.adjustZoom(1);
                break;
            case KeyEvent.VK_UP:
                map.dragMap(0, s40);
                break;
            case KeyEvent.VK_DOWN:
                map.dragMap(0, -s40);
                break;
            case KeyEvent.VK_LEFT:
                map.dragMap(s40, 0);
                break;
            case KeyEvent.VK_RIGHT:
                map.dragMap(-s40, 0);
                break;
        }
    }
    @Override
    public void mouseClicked(MouseEvent e) { }
    @Override
    public void mouseEntered(MouseEvent e) { }
    @Override
    public void mouseExited(MouseEvent e) { }
    @Override
    public void mousePressed(MouseEvent e) { }
    @Override
    public void mouseReleased(MouseEvent e) { }

    final class ExitButtonPanel extends BasePanel implements MouseListener, MouseMotionListener {
        private static final long serialVersionUID = 1L;
        private final Color redEdgeC = new Color(72,14,14);
        private final Color redMidC = new Color(126,28,28);
        private LinearGradientPaint redBackground;
        private final Rectangle exitBox = new Rectangle();
        private Shape hoverTarget;
        Shape textureClip;

        public ExitButtonPanel() { init(); }
        private void init() {
            setBackground(MainUI.paneBackground());
            setOpaque(false);
            addMouseListener(this);
            addMouseMotionListener(this);
        }
        @Override
        public String textureName()    { return TEXTURE_GRAY; }
        @Override
        public Shape textureClip()     { return textureClip; }
        @Override
        public void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            super.paintComponent(g);

            int w = getWidth();
            int h = getHeight();
            textureClip = new Rectangle2D.Float(0, 0, w, h);

            int buttonW = scaled(150);
            int buttonH = s30;
            int buttonX = (w-buttonW)/2;
            int buttonY = h-buttonH-s10;

            if (redBackground == null) {
                float[] dist = {0.0f, 0.5f, 1.0f};
                Point2D ptStart = new Point2D.Float(buttonX, 0);
                Point2D ptEnd = new Point2D.Float(buttonX+buttonW, 0);
                Color[] redColors = {redEdgeC, redMidC, redEdgeC};
                redBackground = new LinearGradientPaint(ptStart, ptEnd, dist, redColors);
            }
            exitBox.setBounds(buttonX, buttonY, buttonW, buttonH);
            String label = text("HISTORY_EXIT");
            g.setFont(narrowFont(20));
            int sw = g.getFontMetrics().stringWidth(label);
            g.setColor(SystemPanel.blackText);
            g.fillRoundRect(buttonX+s3, buttonY+s3, buttonW, buttonH, s8, s8);
            g.setPaint(redBackground);
            g.fillRoundRect(buttonX, buttonY, buttonW, buttonH, s8, s8);
            Stroke prevStr = g.getStroke();
            Color c0;
            boolean hovering = hoverTarget == exitBox;
            if (hovering) {
                c0 = SystemPanel.yellowText;
                g.setStroke(stroke2);
            }
            else {
                c0 = SystemPanel.whiteText;
                g.setStroke(BasePanel.stroke1);
            }
            g.setColor(c0);
            g.drawRoundRect(buttonX, buttonY, buttonW, buttonH, s8, s8);
            g.setStroke(prevStr);
            int x2a = buttonX + ((buttonW-sw)/2);
            drawShadowedString(g, label, x2a, buttonY+buttonH-s8, Color.black, c0);
        }
        @Override
        public void mouseClicked(MouseEvent e) { }
        @Override
        public void mousePressed(MouseEvent e) { }
        @Override
        public void mouseReleased(MouseEvent e) {
            if (hoverTarget == exitBox)
                exit();
        }
        @Override
        public void mouseEntered(MouseEvent e) { }
        @Override
        public void mouseExited(MouseEvent e) {
            if (hoverTarget != null) {
                hoverTarget = null;
                repaint();
            }
        }
        @Override
        public void mouseDragged(MouseEvent e) { }
        @Override
        public void mouseMoved(MouseEvent e) {
            Shape prevHover = hoverTarget;
            hoverTarget = exitBox.contains(e.getX(), e.getY()) ? exitBox : null;
            if (prevHover != hoverTarget)
                repaint();
        }
    }
    public class GalaxyMapPane extends BasePanel implements IMapHandler {
        private static final long serialVersionUID = 1L;
        private LinearGradientPaint backGradient;
        public GalaxyMapPane() {
            init0();
        }
        private void init0() {
            int w, h;
            if (!UserPreferences.windowed()) {
                Dimension size = Rotp.getSize();
                w = size.width;
                h = size.height;
            }
            else {
                w = scaled(Rotp.IMG_W);
                h = scaled(Rotp.IMG_H);
            }

            setBorder(newEmptyBorder(0,15,15,10));
            map = new GalaxyMapPanel(this);
            map.setBounds(0,0,w,h);

            int bpW = scaled(150);
            int bpH = scaled(50);
            buttonsPanel = new ExitButtonPanel();
            buttonsPanel.setBounds((w-bpW)/2,h-bpH-s15,bpW,bpH);

            setLayout(new BorderLayout());
            add(layers, BorderLayout.CENTER);

            layers.add(buttonsPanel, JLayeredPane.PALETTE_LAYER);
            layers.add(map, JLayeredPane.DEFAULT_LAYER);
            setOpaque(false);
        }
        @Override
        public GalaxyMapPanel map()         { return map; }
        @Override
        public void drawTitle(Graphics2D g) {
            int w = getWidth();
            g.setFont(narrowFont(30));
            String title = empire.replaceTokens(text("RACES_STATUS_THE_EMPIRE"), "alien");
            int sw = g.getFontMetrics().stringWidth(title);
            g.setColor(SystemPanel.whiteText);
            drawString(g,title, (w-sw)/2, s24);
        }
        @Override
        public Color shadeC()                          { return Color.darkGray; }
        @Override
        public Color backC()                           { return Color.gray; }
        @Override
        public Color lightC()                          { return Color.lightGray; }
        @Override
        public float systemClickRadius()               { return 1.0f; }
        @Override
        public boolean canChangeMapScales()            { return true; }
        @Override
        public boolean showSystemName(StarSystem s)    { return true; }
        @Override
        public boolean drawStargate(StarSystem s)      { return false; }
        @Override
        public boolean drawShips()                     { return false; }
        @Override
        public boolean showAlerts()                     { return false; }
        // this is the key override: the halo the main map draws around the
        // player's own territory is drawn instead around this empire's territory
        // (as known by the player)
        @Override
        public Empire empireBoundaries()                { return empire; }
        // the player's fogged knowledge, or the viewed empire's own knowledge
        @Override
        public Empire viewpointEmpire()                 { return viewpoint(); }
        @Override
        public List<Sprite> controlSprites()      { return controls; }
        @Override
        public boolean shouldDrawSprite(Sprite s) {
            return (s instanceof StarSystem)
                || (s instanceof Nebula)
                || controls.contains(s);
        }
        @Override
        public void checkMapInitialized() {
            Boolean inited = (Boolean) sessionVar("EMPIREVIEWUI_MAP_INITIALIZED");
            if (inited == null) {
                map.initializeMapData();
                float[] b = knownBounds();
                map.centerX(avg(b[0], b[1]));
                map.centerY(avg(b[2], b[3]));
                map.setBounds(b[0]-3, b[1]+6, b[2]-6, b[3]);
                sessionVar("EMPIREVIEWUI_MAP_INITIALIZED", true);
                map.init();
            }
        }
        @Override
        public Location mapFocus() {
            Location loc = (Location) sessionVar("EMPIREVIEWUI_MAP_FOCUS");
            if (loc == null) {
                loc = new Location();
                sessionVar("EMPIREVIEWUI_MAP_FOCUS", loc);
            }
            return loc;
        }
        @Override
        public void hoveringOverSprite(Sprite o) {
            if (o == lastHoveringSprite())
                return;

            if (lastHoveringSprite() != null)
                lastHoveringSprite().mouseExit(map);
            lastHoveringSprite(o);

            if (hoveringSprite() != null)
                hoveringSprite().mouseExit(map);
            hoveringSprite(o);
            if (hoveringSprite() != null)
                hoveringSprite().mouseEnter(map);
            repaint();
        }
        @Override
        public void clickingOnSprite(Sprite o, int cnt, boolean rightClick, boolean click, boolean middleClick, MouseEvent e) {
            if (controls.contains(o)) {
                o.click(map, cnt, rightClick, click, middleClick, e);
                map.repaint();
            }
        }
        @Override
        public boolean isClicked(Sprite s)             { return false; }
        @Override
        public boolean isHovering(Sprite s)            { return false; }
        @Override
        public Sprite hoveringSprite()           { return (Sprite) sessionVar("EMPIREVIEWUI_HOVERING_SPRITE"); }
        public void hoveringSprite(Sprite s)     {
            sessionVar("EMPIREVIEWUI_HOVERING_SPRITE", s);
        }
        public Sprite lastHoveringSprite()       { return (Sprite) sessionVar("EMPIREVIEWUI_LAST_HOVERING_SPRITE"); }
        public void lastHoveringSprite(Sprite s) { sessionVar("EMPIREVIEWUI_LAST_HOVERING_SPRITE", s); }
        @Override
        public Sprite clickedSprite()      { return (Sprite) sessionVar("EMPIREVIEWUI_CLICKED_SPRITE"); }
        @Override
        public void clickedSprite(Sprite s) { sessionVar("EMPIREVIEWUI_CLICKED_SPRITE", s); }
        @Override
        public void reselectCurrentSystem() {}
        @Override
        public Border mapBorder() { return shadedBorder(); }
        @Override
        public float startingScalePct() { return galaxy().maxScaleAdj(); }
        @Override
        public void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0;
            super.paintComponent(g);
            int w = getWidth();
            int h = getHeight();
            if (backGradient == null) {
                Point2D start = new Point2D.Float(0, h / 2);
                Point2D end = new Point2D.Float(0, h);
                float[] dist = {0.0f, 1.0f};
                Color[] colors = {Color.black, MainUI.paneBackground};
                backGradient = new LinearGradientPaint(start, end, dist, colors);
            }
            g.setPaint(backGradient);
            g.fillRect(0,h/2,w, h/2);
        }
    }
}
