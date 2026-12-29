package com.etheller.warsmash.parsers.fdf.frames;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.etheller.warsmash.parsers.fdf.GameUI;
import com.etheller.warsmash.parsers.fdf.datamodel.AnchorDefinition;
import com.etheller.warsmash.parsers.fdf.datamodel.FramePoint;
import com.etheller.warsmash.util.Log;

public abstract class AbstractRenderableFrame implements UIFrame {
	private static final FramePoint[] LEFT_ANCHOR_PRIORITY = { FramePoint.LEFT, FramePoint.TOPLEFT,
			FramePoint.BOTTOMLEFT };
	private static final FramePoint[] RIGHT_ANCHOR_PRIORITY = { FramePoint.RIGHT, FramePoint.TOPRIGHT,
			FramePoint.BOTTOMRIGHT };
	private static final FramePoint[] CENTER_HORIZ_ANCHOR_PRIORITY = { FramePoint.CENTER, FramePoint.TOP,
			FramePoint.BOTTOM };
	private static final FramePoint[] CENTER_VERT_ANCHOR_PRIORITY = { FramePoint.CENTER, FramePoint.LEFT,
			FramePoint.RIGHT };
	private static final FramePoint[] TOP_ANCHOR_PRIORITY = { FramePoint.TOP, FramePoint.TOPLEFT, FramePoint.TOPRIGHT };
	private static final FramePoint[] BOTTOM_ANCHOR_PRIORITY = { FramePoint.BOTTOM, FramePoint.BOTTOMLEFT,
			FramePoint.BOTTOMRIGHT };
	private static final boolean DEBUG_LOG = false;
	protected String name;
	protected UIFrame parent;
	protected boolean visible = true;
	/** A map script hid the frame: the game keeps showing and hiding it as it likes, and it stays out of sight. */
	private boolean scriptHidden;
	/** Set by the one that keeps a copy of what scripts read of this frame; used on the thread that changes frames. */
	private FrameWatcher watcher;
	/** The interface's two places for frames, found on the first need. */
	private FieldSpace fieldSpace;
	/** A map's script made the frame. */
	private boolean scriptMade;
	/** Whether the frame is on the field (see {@link FieldSpace}), as of the changes counted by the stamp. */
	private boolean field;
	private int fieldStamp;
	private boolean replaced;
	private float renderScale = 1f;
	protected int level;
	private float renderAlpha = 1f;
	/** The owner and the holder of a frame kept beside its owner (a button keeps no children), whose opacity still reaches it. */
	private UIFrame heldOwner;
	private UIFrame heldHolder;
	protected final Rectangle renderBounds = new Rectangle(0, 0, 0, 0); // in libgdx rendering space
	private final EnumMap<FramePoint, FramePointAssignment> framePointToAssignment = new EnumMap<>(FramePoint.class);
	/**
	 * Points that SetAllPoints filled in rather than that were set: a point set on the same edge decides it. A
	 * backdrop of SetAllPoints that a script moves with SetAbsPoint(BOTTOMLEFT) and SetAbsPoint(TOPRIGHT) to cover
	 * the widescreen side of the screen otherwise kept the parent's TOPLEFT and RIGHT and covered the 4:3 middle.
	 */
	private final EnumSet<FramePoint> filledPoints = EnumSet.noneOf(FramePoint.class);
	protected float assignedHeight;
	protected float assignedWidth;

	private FieldSpace fieldSpace() {
		if (this.fieldSpace == null) {
			for (UIFrame frame = this; frame != null; frame = frame.getParent()) {
				if (frame instanceof GameUI) {
					this.fieldSpace = ((GameUI) frame).getFieldSpace();
					break;
				}
			}
		}
		return this.fieldSpace;
	}

	private void placesChanged() {
		if (this.fieldSpace != null) {
			this.fieldSpace.stamp++;
		}
	}

	/** A map's script made the frame: with no point to say otherwise it stands on the screen as at the usual size. */
	public void setScriptMade() {
		this.scriptMade = true;
		final FieldSpace space = fieldSpace();
		if (space != null) {
			space.use();
		}
	}

	/**
	 * Whether the frame is laid out on the field of the usual size while the game's own interface is larger: a script
	 * put it, or what it is anchored to or held by, on the screen rather than on a part of the game's interface. False
	 * at the usual size, where the two are the same.
	 */
	public boolean isOnField() {
		final FieldSpace space = fieldSpace();
		if ((space == null) || !space.isSplit()) {
			return false;
		}
		if (this.fieldStamp != space.stamp) {
			// set first, so that frames anchored to one another end the search
			this.fieldStamp = space.stamp;
			this.field = false;
			this.field = findField();
		}
		return this.field;
	}

	private static boolean isOnField(final UIFrame frame) {
		return (frame instanceof AbstractRenderableFrame) && ((AbstractRenderableFrame) frame).isOnField();
	}

	private boolean findField() {
		if ((this.parent == null) || (this instanceof GameUI)) {
			return false;
		}
		if (this.framePointToAssignment.isEmpty()) {
			return this.parent instanceof GameUI ? this.scriptMade : isOnField(this.parent);
		}
		for (final FramePointAssignment assignment : this.framePointToAssignment.values()) {
			if (!(assignment instanceof SetPoint)) {
				continue;
			}
			final UIFrame other = ((SetPoint) assignment).getOther();
			if ((other == null) || (other == this)) {
				continue;
			}
			if (isOnField(other)
					|| ((this.scriptMade || (assignment instanceof ScriptPoint)) && isScreen(other))) {
				return true;
			}
		}
		return false;
	}

	/** The frames that stand for the screen itself rather than for a part of the game's interface. */
	private static boolean isScreen(final UIFrame frame) {
		if (frame instanceof GameUI) {
			return true;
		}
		final String name = frame.getName();
		return "ConsoleUI".equals(name) || "ConsoleUIBackdrop".equals(name) || "WorldFrame".equals(name)
				|| "FullScreenHelperFrame".equals(name);
	}

	/** A point of the game's interface in the units this frame's bounds are in. */
	public static float fromHudX(final UIFrame frame, final float x) {
		return isOnField(frame) ? ((AbstractRenderableFrame) frame).fieldSpace.toFieldX(x) : x;
	}

	public static float fromHudY(final UIFrame frame, final float y) {
		return isOnField(frame) ? ((AbstractRenderableFrame) frame).fieldSpace.toFieldY(y) : y;
	}

	/** A point of this frame's bounds in the units of the game's interface, which the screen is unprojected to. */
	public static float toHudX(final UIFrame frame, final float x) {
		return isOnField(frame) ? ((AbstractRenderableFrame) frame).fieldSpace.toHudX(x) : x;
	}

	public static float toHudY(final UIFrame frame, final float y) {
		return isOnField(frame) ? ((AbstractRenderableFrame) frame).fieldSpace.toHudY(y) : y;
	}

	/** The frame's bounds in the units of the game's interface. */
	public Rectangle getHudBounds(final Rectangle out) {
		out.set(this.renderBounds);
		if (isOnField()) {
			final float zoom = this.fieldSpace.zoom();
			out.set(this.fieldSpace.toHudX(out.x), this.fieldSpace.toHudY(out.y), out.width / zoom, out.height / zoom);
		}
		return out;
	}

	private float anchorX(final FramePointAssignment anchor, final GameUI gameUI, final Viewport viewport) {
		final FieldSpace space = fieldSpace();
		if ((space != null) && space.isSplit() && (anchor instanceof SetPoint)) {
			final SetPoint point = (SetPoint) anchor;
			final UIFrame other = point.getOther();
			final boolean mine = isOnField();
			if ((other != null) && (mine != isOnField(other))) {
				if (!mine) {
					return space.toHudX(other.getFramePointX(point.getOtherPoint())) + point.getX();
				}
				return (other instanceof GameUI ? ((GameUI) other).getFieldPointX(point.getOtherPoint())
						: space.toFieldX(other.getFramePointX(point.getOtherPoint()))) + point.getX();
			}
		}
		return anchor.getX(gameUI, viewport);
	}

	private float anchorY(final FramePointAssignment anchor, final GameUI gameUI, final Viewport viewport) {
		final FieldSpace space = fieldSpace();
		if ((space != null) && space.isSplit() && (anchor instanceof SetPoint)) {
			final SetPoint point = (SetPoint) anchor;
			final UIFrame other = point.getOther();
			final boolean mine = isOnField();
			if ((other != null) && (mine != isOnField(other))) {
				if (!mine) {
					return space.toHudY(other.getFramePointY(point.getOtherPoint())) + point.getY();
				}
				return (other instanceof GameUI ? ((GameUI) other).getFieldPointY(point.getOtherPoint())
						: space.toFieldY(other.getFramePointY(point.getOtherPoint()))) + point.getY();
			}
		}
		return anchor.getY(gameUI, viewport);
	}

	public AbstractRenderableFrame(final String name, final UIFrame parent) {
		this.name = name;
		this.parent = parent;
	}

	@Override
	public void setSetAllPoints(final boolean setAllPoints) {
		placesChanged();
		for (final FramePoint framePoint : FramePoint.values()) {
			if (!this.framePointToAssignment.containsKey(framePoint)) {
				this.framePointToAssignment.put(framePoint, new SetPoint(framePoint, this.parent, framePoint, 0, 0));
				this.filledPoints.add(framePoint);
			}
		}
	}

	@Override
	public void setSetAllPoints(final boolean setAllPoints, final float inset) {
		placesChanged();
		this.framePointToAssignment.put(FramePoint.TOPLEFT,
				new SetPoint(FramePoint.TOPLEFT, this.parent, FramePoint.TOPLEFT, inset, -inset));
		this.framePointToAssignment.put(FramePoint.LEFT,
				new SetPoint(FramePoint.LEFT, this.parent, FramePoint.LEFT, inset, 0));
		this.framePointToAssignment.put(FramePoint.BOTTOMLEFT,
				new SetPoint(FramePoint.BOTTOMLEFT, this.parent, FramePoint.BOTTOMLEFT, inset, inset));
		this.framePointToAssignment.put(FramePoint.BOTTOM,
				new SetPoint(FramePoint.BOTTOM, this.parent, FramePoint.BOTTOM, 0, inset));
		this.framePointToAssignment.put(FramePoint.BOTTOMRIGHT,
				new SetPoint(FramePoint.BOTTOMRIGHT, this.parent, FramePoint.BOTTOMRIGHT, -inset, inset));
		this.framePointToAssignment.put(FramePoint.RIGHT,
				new SetPoint(FramePoint.RIGHT, this.parent, FramePoint.RIGHT, -inset, 0));
		this.framePointToAssignment.put(FramePoint.TOPRIGHT,
				new SetPoint(FramePoint.TOPRIGHT, this.parent, FramePoint.TOPRIGHT, -inset, -inset));
		this.framePointToAssignment.put(FramePoint.TOP,
				new SetPoint(FramePoint.TOP, this.parent, FramePoint.TOP, 0, -inset));
		this.framePointToAssignment.put(FramePoint.CENTER,
				new SetPoint(FramePoint.CENTER, this.parent, FramePoint.CENTER, 0, 0));
	}

	@Override
	public void setWidth(final float width) {
		this.assignedWidth = width;
		this.renderBounds.width = width;
	}

	@Override
	public float getAssignedWidth() {
		return this.assignedWidth;
	}

	@Override
	public float getAssignedHeight() {
		return this.assignedHeight;
	}

	@Override
	public void setHeight(final float height) {
		this.assignedHeight = height;
		this.renderBounds.height = height;
	}

	private FramePointAssignment getByPriority(final FramePoint[] priorities) {
		FramePointAssignment filled = null;
		for (final FramePoint priorityFramePoint : priorities) {
			final FramePointAssignment framePointAssignment = this.framePointToAssignment.get(priorityFramePoint);
			if (framePointAssignment != null) {
				if (!this.filledPoints.contains(priorityFramePoint)) {
					return framePointAssignment;
				}
				if (filled == null) {
					filled = framePointAssignment;
				}
			}
		}
		return filled;
	}

	public void clearFramePointAssignments() {
		placesChanged();
		this.framePointToAssignment.clear();
		this.filledPoints.clear();
	}

	/** What places the frame, in the order of the points. */
	public List<FramePointAssignment> getFramePointAssignments() {
		return new ArrayList<>(this.framePointToAssignment.values());
	}

	/** The points the frame has, in the same order. */
	public List<FramePoint> getFramePoints() {
		return new ArrayList<>(this.framePointToAssignment.keySet());
	}

	/** Whether SetAllPoints filled the point in, so that a point set on the same edge decides it. */
	public boolean isFilledPoint(final FramePoint framePoint) {
		return this.filledPoints.contains(framePoint);
	}

	/** Whether the frame has points and SetAllPoints filled in every one; asked every frame, so it makes nothing. */
	public boolean hasOnlyFilledPoints() {
		return !this.framePointToAssignment.isEmpty()
				&& (this.filledPoints.size() == this.framePointToAssignment.size());
	}

	public void removeFramePoint(final FramePoint framePoint) {
		placesChanged();
		this.framePointToAssignment.remove(framePoint);
		this.filledPoints.remove(framePoint);
	}

	/** Puts back a point that SetAllPoints had filled in. */
	public void addFilledPoint(final SetPoint setPoint) {
		placesChanged();
		this.framePointToAssignment.put(setPoint.getMyPoint(), setPoint);
		this.filledPoints.add(setPoint.getMyPoint());
	}

	/** Whether the frame has no point but this one (none when null), so nothing else has placed it since. */
	public boolean isPlacedOnlyBy(final SetPoint setPoint) {
		if (setPoint == null) {
			return this.framePointToAssignment.isEmpty();
		}
		return (this.framePointToAssignment.size() == 1)
				&& (this.framePointToAssignment.get(setPoint.getMyPoint()) == setPoint);
	}

	/** Whether the frame has this very point already. */
	public boolean hasSetPoint(final FramePoint point, final UIFrame other, final FramePoint otherPoint, final float x,
			final float y) {
		final FramePointAssignment assignment = this.framePointToAssignment.get(point);
		if (!(assignment instanceof SetPoint)) {
			return false;
		}
		final SetPoint own = (SetPoint) assignment;
		return (own.getOther() == other) && (own.getOtherPoint() == otherPoint) && (own.getX() == x)
				&& (own.getY() == y);
	}

	/** Whether the game shows the frame, whatever a script has hidden over it. */
	public boolean isShownByGame() {
		return this.visible;
	}

	/** Opposite anchors decide the size of a frame; a size given before them does not apply. */
	public void anchorsDecideSize() {
		if ((getLeftAnchor() != null) && (getRightAnchor() != null)) {
			this.assignedWidth = 0;
		}
		if ((getTopAnchor() != null) && (getBottomAnchor() != null)) {
			this.assignedHeight = 0;
		}
	}

	/** The width the frame has: its own, else what its left and right points leave between them; 0 when neither. */
	protected float anchoredWidth(final GameUI gameUI, final Viewport viewport) {
		if (this.assignedWidth != 0) {
			return this.assignedWidth;
		}
		final FramePointAssignment left = getLeftAnchor();
		final FramePointAssignment right = getRightAnchor();
		return (left != null) && (right != null) ? Math.max(0, anchorX(right, gameUI, viewport) - anchorX(left, gameUI, viewport))
				: 0;
	}

	private FramePointAssignment getLeftAnchor() {
		return getByPriority(LEFT_ANCHOR_PRIORITY);
	}

	private FramePointAssignment getRightAnchor() {
		return getByPriority(RIGHT_ANCHOR_PRIORITY);
	}

	private FramePointAssignment getTopAnchor() {
		return getByPriority(TOP_ANCHOR_PRIORITY);
	}

	private FramePointAssignment getBottomAnchor() {
		return getByPriority(BOTTOM_ANCHOR_PRIORITY);
	}

	private FramePointAssignment getCenterHorizontalAnchor() {
		return getByPriority(CENTER_HORIZ_ANCHOR_PRIORITY);
	}

	private FramePointAssignment getCenterVerticalAnchor() {
		return getByPriority(CENTER_VERT_ANCHOR_PRIORITY);
	}

	@Override
	public float getFramePointX(final FramePoint framePoint) {
		switch (framePoint) {
		case CENTER:
		case BOTTOM:
		case TOP:
			return this.renderBounds.x + (this.renderBounds.width / 2);
		case BOTTOMLEFT:
		case LEFT:
		case TOPLEFT:
			return this.renderBounds.x;
		case BOTTOMRIGHT:
		case RIGHT:
		case TOPRIGHT:
			return this.renderBounds.x + this.renderBounds.width;
		default:
			return 0;
		}
	}

	@Override
	public void setFramePointX(final FramePoint framePoint, final float x) {
		if (this.renderBounds.width == 0) {
			this.renderBounds.x = x;
			return;
		}
		switch (framePoint) {
		case CENTER:
		case BOTTOM:
		case TOP:
			this.renderBounds.x = x - (this.renderBounds.width / 2);
			return;
		case BOTTOMLEFT:
		case LEFT:
		case TOPLEFT:
			if (getRightAnchor() != null) {
				final float oldRightX = this.renderBounds.x + this.renderBounds.width;
				this.renderBounds.x = x;
				this.renderBounds.width = oldRightX - x;
			}
			else {
				// no right anchor, keep width
				this.renderBounds.x = x;
			}
			return;
		case BOTTOMRIGHT:
		case RIGHT:
		case TOPRIGHT:
			if (getLeftAnchor() != null) {
				this.renderBounds.width = x - this.renderBounds.x;
			}
			else {
				this.renderBounds.x = x - this.renderBounds.width;
			}
			return;
		default:
			return;
		}
	}

	@Override
	public float getFramePointY(final FramePoint framePoint) {
		switch (framePoint) {
		case LEFT:
		case CENTER:
		case RIGHT:
			return this.renderBounds.y + (this.renderBounds.height / 2);
		case BOTTOMLEFT:
		case BOTTOM:
		case BOTTOMRIGHT:
			return this.renderBounds.y;
		case TOPLEFT:
		case TOP:
		case TOPRIGHT:
			return this.renderBounds.y + this.renderBounds.height;
		default:
			return 0;
		}
	}

	@Override
	public void setFramePointY(final FramePoint framePoint, final float y) {
		if (this.renderBounds.height == 0) {
			this.renderBounds.y = y;
			return;
		}
		switch (framePoint) {
		case LEFT:
		case CENTER:
		case RIGHT:
			this.renderBounds.y = y - (this.renderBounds.height / 2);
			return;
		case TOPLEFT:
		case TOP:
		case TOPRIGHT:
			if (getBottomAnchor() != null) {
				this.renderBounds.height = y - this.renderBounds.y;
			}
			else {
				this.renderBounds.y = y - this.renderBounds.height;
			}
			return;
		case BOTTOMLEFT:
		case BOTTOM:
		case BOTTOMRIGHT:
			if (getTopAnchor() != null) {
				final float oldBottomY = this.renderBounds.y + this.renderBounds.height;
				this.renderBounds.y = y;
				this.renderBounds.height = oldBottomY - y;
			}
			else {
				this.renderBounds.y = y;
			}
			return;
		default:
			return;
		}
	}

	@Override
	public void addAnchor(final AnchorDefinition anchorDefinition) {
		placesChanged();
		this.filledPoints.remove(anchorDefinition.getMyPoint());
		this.framePointToAssignment.put(anchorDefinition.getMyPoint(), new SetPoint(anchorDefinition.getMyPoint(),
				this.parent, anchorDefinition.getMyPoint(), anchorDefinition.getX(), anchorDefinition.getY()));
	}

	@Override
	public void addSetPoint(final SetPoint setPointDefinition) {
		placesChanged();
		this.filledPoints.remove(setPointDefinition.getMyPoint());
		this.framePointToAssignment.put(setPointDefinition.getMyPoint(), setPointDefinition);
	}

	protected final void setFramePointAssignment(final FramePoint framePoint, final FramePointAssignment assignment) {
		placesChanged();
		this.filledPoints.remove(framePoint);
		this.framePointToAssignment.put(framePoint, assignment);
	}

	@Override
	public void positionBounds(final GameUI gameUI, final Viewport viewport) {
		if (this.parent == null) {
			// TODO this is a bit of a hack, remove later
			return;
		}
		if (this.framePointToAssignment.isEmpty()) {
			if ((this.parent instanceof GameUI) && isOnField()) {
				this.renderBounds.x = ((GameUI) this.parent).getFieldPointX(FramePoint.LEFT);
				this.renderBounds.y = ((GameUI) this.parent).getFieldPointY(FramePoint.BOTTOM);
			}
			else {
				this.renderBounds.x = fromParentX(this.parent.getFramePointX(FramePoint.LEFT));
				this.renderBounds.y = fromParentY(this.parent.getFramePointY(FramePoint.BOTTOM));
			}
		}
		else {
			final FramePointAssignment leftAnchor = getLeftAnchor();
			final FramePointAssignment rightAnchor = getRightAnchor();
			final FramePointAssignment topAnchor = getTopAnchor();
			final FramePointAssignment bottomAnchor = getBottomAnchor();
			final FramePointAssignment centerHorizontalAnchor = getCenterHorizontalAnchor();
			final FramePointAssignment centerVerticalAnchor = getCenterVerticalAnchor();
			if (leftAnchor != null) {
				this.renderBounds.x = anchorX(leftAnchor, gameUI, viewport);
				if (this.assignedWidth == 0) {
					if (rightAnchor != null) {
						this.renderBounds.width = anchorX(rightAnchor, gameUI, viewport) - this.renderBounds.x;
					}
					else if (centerHorizontalAnchor != null) {
						this.renderBounds.width = (anchorX(centerHorizontalAnchor, gameUI, viewport) - this.renderBounds.x)
								* 2;
					}
				}
			}
			else if (rightAnchor != null) {
				final float right = anchorX(rightAnchor, gameUI, viewport);
				if ((this.assignedWidth == 0) && (centerHorizontalAnchor != null)) {
					this.renderBounds.width = (right - anchorX(centerHorizontalAnchor, gameUI, viewport)) * 2;
				}
				this.renderBounds.x = right - this.renderBounds.width;
			}
			else if (centerHorizontalAnchor != null) {
				this.renderBounds.x = anchorX(centerHorizontalAnchor, gameUI, viewport) - (this.renderBounds.width / 2);
			}
			if (bottomAnchor != null) {
				this.renderBounds.y = anchorY(bottomAnchor, gameUI, viewport);
				if (this.assignedHeight == 0) {
					if (topAnchor != null) {
						this.renderBounds.height = anchorY(topAnchor, gameUI, viewport) - this.renderBounds.y;
					}
					else if (centerVerticalAnchor != null) {
						this.renderBounds.height = (anchorY(centerVerticalAnchor, gameUI, viewport) - this.renderBounds.y)
								* 2;
					}
				}
			}
			else if (topAnchor != null) {
				final float top = anchorY(topAnchor, gameUI, viewport);
				if ((this.assignedHeight == 0) && (centerVerticalAnchor != null)) {
					this.renderBounds.height = (top - anchorY(centerVerticalAnchor, gameUI, viewport)) * 2;
				}
				this.renderBounds.y = top - this.renderBounds.height;
			}
			else if (centerVerticalAnchor != null) {
				this.renderBounds.y = anchorY(centerVerticalAnchor, gameUI, viewport) - (this.renderBounds.height / 2);
			}
		}
		if (DEBUG_LOG) {
			Log.info(getClass().getSimpleName() + ":" + this.name + ":" + hashCode()
					+ " finishing position bounds: " + this.renderBounds);
		}
		innerPositionBounds(gameUI, viewport);
	}

	private float fromParentX(final float x) {
		return isOnField(this.parent) == isOnField() ? x : isOnField() ? fromHudX(this, x) : toHudX(this.parent, x);
	}

	private float fromParentY(final float y) {
		return isOnField(this.parent) == isOnField() ? y : isOnField() ? fromHudY(this, y) : toHudY(this.parent, y);
	}

	protected abstract void innerPositionBounds(GameUI gameUI, final Viewport viewport);

	@Override
	public boolean isVisible() {
		return this.visible && !this.scriptHidden && !this.replaced;
	}

	/**
	 * Hides a frame that another way of showing the same things takes the place of, apart from what the game and the
	 * scripts say of the frame's visibility, which stays as it is for when the frame comes back.
	 */
	public void setReplaced(final boolean replaced) {
		this.replaced = replaced;
	}

	public boolean isReplaced() {
		return this.replaced;
	}

	public void setScriptHidden(final boolean scriptHidden) {
		this.scriptHidden = scriptHidden;
		notifyWatcher();
	}

	public void setWatcher(final FrameWatcher watcher) {
		this.watcher = watcher;
	}

	/** Tells the watcher that the text, the value, the opacity or the enabling of this frame is not what it was. */
	protected final void notifyValues() {
		final FrameWatcher watching = this.watcher;
		if (watching != null) {
			watching.valuesChanged(this);
		}
	}

	/** Tells the watcher that the visibility, the parent or the children of this frame are not what they were. */
	public void notifyWatcher() {
		final FrameWatcher watching = this.watcher;
		if (watching != null) {
			watching.changed(this);
		}
	}

	/**
	 * A frame made under an owner that keeps no children of its own is held by the root, so the owner's hiding does not
	 * reach it by the usual way of the owner not drawing its children.
	 */
	public boolean isHiddenByAncestor() {
		if (standsAlone()) {
			return false;
		}
		for (UIFrame ancestor = this.parent; ancestor != null; ancestor = ancestor.getParent()) {
			if (!ancestor.isVisible()) {
				return true;
			}
			if ((ancestor instanceof AbstractRenderableFrame) && ((AbstractRenderableFrame) ancestor).standsAlone()) {
				break;
			}
		}
		return false;
	}

	/** Whether the hiding of its parents does not reach this frame and what it holds at the moment. */
	protected boolean standsAlone() {
		return false;
	}

	public boolean isScriptHidden() {
		return this.scriptHidden;
	}

	/**
	 * Draws the frame and what it holds enlarged about the point it is placed by, or about its center when more points
	 * place it; input finds it where it is drawn.
	 */
	public void setRenderScale(final float renderScale) {
		this.renderScale = renderScale;
	}

	public float getRenderScale() {
		return this.renderScale;
	}

	/**
	 * The point a scale leaves in place: a frame placed by a single point keeps that point where it was put (a text
	 * hung by its top from an icon stays under the icon), any other frame keeps its center.
	 */
	public float getScalePivotX() {
		return this.renderBounds.x + (this.renderBounds.width * pivotFraction(true));
	}

	public float getScalePivotY() {
		return this.renderBounds.y + (this.renderBounds.height * pivotFraction(false));
	}

	/** Whether two or more points place the frame, so that they and not a size say where it lies. */
	protected final boolean isPlacedBySeveralPoints() {
		return this.framePointToAssignment.size() > 1;
	}

	private float pivotFraction(final boolean horizontal) {
		if (this.framePointToAssignment.size() != 1) {
			return 0.5f;
		}
		switch (this.framePointToAssignment.keySet().iterator().next()) {
		case TOPLEFT:
			return horizontal ? 0 : 1;
		case TOP:
			return horizontal ? 0.5f : 1;
		case TOPRIGHT:
			return 1;
		case LEFT:
			return horizontal ? 0 : 0.5f;
		case RIGHT:
			return horizontal ? 1 : 0.5f;
		case BOTTOMLEFT:
			return 0;
		case BOTTOM:
			return horizontal ? 0.5f : 0;
		case BOTTOMRIGHT:
			return horizontal ? 1 : 0;
		default:
			return 0.5f;
		}
	}

	/** The point of the frame's parent that lands on a point of the screen once this frame's scale is undone. */
	public static float localX(final UIFrame frame, final float x) {
		if ((frame instanceof AbstractRenderableFrame) && (((AbstractRenderableFrame) frame).renderScale != 1f)) {
			final AbstractRenderableFrame scaled = (AbstractRenderableFrame) frame;
			final float center = scaled.getScalePivotX();
			return center + ((x - center) / scaled.renderScale);
		}
		return x;
	}

	public static float localY(final UIFrame frame, final float y) {
		if ((frame instanceof AbstractRenderableFrame) && (((AbstractRenderableFrame) frame).renderScale != 1f)) {
			final AbstractRenderableFrame scaled = (AbstractRenderableFrame) frame;
			final float center = scaled.getScalePivotY();
			return center + ((y - center) / scaled.renderScale);
		}
		return y;
	}

	/**
	 * A frame that has a scale of its own and sits on the screen, or on frames that do, is drawn at that scale alone:
	 * the scale of the frames it is a child of does not shrink it again.
	 */
	boolean ignoresAncestorScale() {
		return ignoresAncestorScale(0);
	}

	private boolean ignoresAncestorScale(final int depth) {
		if ((this.renderScale == 1f) || (depth > 8) || this.framePointToAssignment.isEmpty()) {
			return false;
		}
		for (final FramePointAssignment assignment : this.framePointToAssignment.values()) {
			if (!(assignment instanceof SetPoint)) {
				return false;
			}
			final UIFrame other = ((SetPoint) assignment).getOther();
			if ((other == null) || (other.getParent() == null)) {
				continue;
			}
			if (!((other instanceof AbstractRenderableFrame)
					&& ((AbstractRenderableFrame) other).ignoresAncestorScale(depth + 1))) {
				return false;
			}
		}
		return true;
	}

	/** The frames above one that is drawn at its own scale alone are already off the matrix its children get. */
	private static boolean stopsScaleChain(final UIFrame frame) {
		return (frame instanceof AbstractRenderableFrame) && ((AbstractRenderableFrame) frame).ignoresAncestorScale();
	}

	private boolean hasScaledAncestor() {
		for (UIFrame ancestor = this.parent; ancestor != null; ancestor = ancestor.getParent()) {
			if ((ancestor instanceof AbstractRenderableFrame)
					&& (((AbstractRenderableFrame) ancestor).renderScale != 1f)) {
				return true;
			}
			if (stopsScaleChain(ancestor)) {
				break;
			}
		}
		return false;
	}

	/** The batch's matrix once the scales of the frames this one sits in are taken off again. */
	private void undoAncestorScales(final Matrix4 matrix) {
		for (UIFrame ancestor = this.parent; ancestor != null; ancestor = ancestor.getParent()) {
			if ((ancestor instanceof AbstractRenderableFrame)
					&& (((AbstractRenderableFrame) ancestor).renderScale != 1f)) {
				final AbstractRenderableFrame scaled = (AbstractRenderableFrame) ancestor;
				final float centerX = scaled.getScalePivotX();
				final float centerY = scaled.getScalePivotY();
				matrix.translate(centerX, centerY, 0).scale(1f / scaled.renderScale, 1f / scaled.renderScale, 1f)
						.translate(-centerX, -centerY, 0);
			}
			if (stopsScaleChain(ancestor)) {
				break;
			}
		}
	}

	/**
	 * Puts into the matrix what the scales of the frames this one sits in do to its drawing.
	 *
	 * @param own whether the scale of this frame itself goes in too, which {@link #render} adds
	 */
	public void applyScales(final Matrix4 matrix, final boolean own) {
		if (this.parent instanceof AbstractRenderableFrame) {
			((AbstractRenderableFrame) this.parent).applyScales(matrix, true);
		}
		if (!own) {
			return;
		}
		if (ignoresAncestorScale() && hasScaledAncestor()) {
			undoAncestorScales(matrix);
		}
		if (this.renderScale != 1f) {
			final float centerX = getScalePivotX();
			final float centerY = getScalePivotY();
			matrix.translate(centerX, centerY, 0).scale(this.renderScale, this.renderScale, 1f).translate(-centerX,
					-centerY, 0);
		}
	}

	/** A point the parent received, as the child takes it; inverse of what the drawing does to the child. */
	public static float childX(final UIFrame parent, final UIFrame child, final float x) {
		float result = isOnField(child) == isOnField(parent) ? x
				: isOnField(child) ? fromHudX(child, x) : toHudX(parent, x);
		if ((child instanceof AbstractRenderableFrame) && ((AbstractRenderableFrame) child).ignoresAncestorScale()) {
			for (UIFrame frame = parent; frame != null; frame = frame.getParent()) {
				if ((frame instanceof AbstractRenderableFrame)
						&& (((AbstractRenderableFrame) frame).renderScale != 1f)) {
					final AbstractRenderableFrame scaled = (AbstractRenderableFrame) frame;
					final float center = scaled.getScalePivotX();
					result = center + ((result - center) * scaled.renderScale);
				}
				if (stopsScaleChain(frame)) {
					break;
				}
			}
		}
		return localX(child, result);
	}

	public static float childY(final UIFrame parent, final UIFrame child, final float y) {
		float result = isOnField(child) == isOnField(parent) ? y
				: isOnField(child) ? fromHudY(child, y) : toHudY(parent, y);
		if ((child instanceof AbstractRenderableFrame) && ((AbstractRenderableFrame) child).ignoresAncestorScale()) {
			for (UIFrame frame = parent; frame != null; frame = frame.getParent()) {
				if ((frame instanceof AbstractRenderableFrame)
						&& (((AbstractRenderableFrame) frame).renderScale != 1f)) {
					final AbstractRenderableFrame scaled = (AbstractRenderableFrame) frame;
					final float center = scaled.getScalePivotY();
					result = center + ((result - center) * scaled.renderScale);
				}
				if (stopsScaleChain(frame)) {
					break;
				}
			}
		}
		return localY(child, result);
	}

	public int getLevel() {
		return this.level;
	}

	@Override
	public void setVisible(final boolean visible) {
		this.visible = visible;
		notifyWatcher();
	}

	public void setLevel(final int level) {
		this.level = level;
	}

	@Override
	public final void render(final SpriteBatch batch, final BitmapFont font20, final GlyphLayout glyphLayout) {
		if (this.visible && !this.scriptHidden && !this.replaced && !isHiddenByAncestor()) {
			final FieldSpace space = fieldSpace();
			if ((space == null) || !space.isSplit() || (space.drawing == isOnField())) {
				renderInPlace(batch, font20, glyphLayout);
				return;
			}
			final boolean before = space.drawing;
			space.enter(batch, !before);
			renderInPlace(batch, font20, glyphLayout);
			// the root's children stay as they are for the next one, which saves a flush of the batch for each
			if (!(space.batching && (this.parent instanceof GameUI))) {
				space.enter(batch, before);
			}
		}
	}

	private void renderInPlace(final SpriteBatch batch, final BitmapFont font20, final GlyphLayout glyphLayout) {
		final boolean detached = ignoresAncestorScale() && hasScaledAncestor();
		final Matrix4 attached = detached ? new Matrix4(batch.getTransformMatrix()) : null;
		if (detached) {
			final Matrix4 own = new Matrix4(attached);
			undoAncestorScales(own);
			batch.setTransformMatrix(own);
		}
		if (this.renderScale != 1f) {
			renderScaled(batch, font20, glyphLayout);
		}
		else {
			renderFaded(batch, font20, glyphLayout);
		}
		if (detached) {
			batch.setTransformMatrix(attached);
		}
	}

	private void renderScaled(final SpriteBatch batch, final BitmapFont font20, final GlyphLayout glyphLayout) {
		final float centerX = getScalePivotX();
		final float centerY = getScalePivotY();
		final Matrix4 outer = new Matrix4(batch.getTransformMatrix());
		final Matrix4 scaled = new Matrix4(outer).translate(centerX, centerY, 0).scale(this.renderScale,
				this.renderScale, 1f).translate(-centerX, -centerY, 0);
		batch.setTransformMatrix(scaled);
		renderFaded(batch, font20, glyphLayout);
		batch.setTransformMatrix(outer);
	}

	private void renderFaded(final SpriteBatch batch, final BitmapFont font20, final GlyphLayout glyphLayout) {
		final float alpha = this.renderAlpha * heldOwnerAlpha();
		if ((alpha < 1f) && (batch instanceof FadingSpriteBatch)) {
			if (alpha <= 0f) {
				return;
			}
			final FadingSpriteBatch fadingBatch = (FadingSpriteBatch) batch;
			final float outerAlpha = fadingBatch.getAlphaScale();
			fadingBatch.setAlphaScale(outerAlpha * alpha);
			internalRender(batch, font20, glyphLayout);
			fadingBatch.setAlphaScale(outerAlpha);
		}
		else {
			internalRender(batch, font20, glyphLayout);
		}
	}

	/**
	 * Records that the frame is held beside its owner by a holder further up, not inside the owner, so the owner's
	 * opacity reaches it by this way instead of by the owner drawing its children.
	 */
	public void setHeldBy(final UIFrame owner, final UIFrame holder) {
		this.heldOwner = owner;
		this.heldHolder = holder;
	}

	private float heldOwnerAlpha() {
		float alpha = 1f;
		for (UIFrame frame = this.heldOwner; (frame != null) && (frame != this.heldHolder); frame = frame.getParent()) {
			if (frame instanceof AbstractRenderableFrame) {
				alpha *= ((AbstractRenderableFrame) frame).renderAlpha;
			}
		}
		return alpha;
	}

	/** Whether the frame is fully see-through, by its own opacity or its owner's: it is neither drawn nor hit. */
	public boolean isTransparent() {
		return (this.renderAlpha <= 0f) || ((this.heldOwner != null) && (heldOwnerAlpha() <= 0f));
	}

	/**
	 * Opacity of this frame and everything drawn inside it, when drawn through a {@link FadingSpriteBatch}.
	 */
	public void setRenderAlpha(final float renderAlpha) {
		this.renderAlpha = renderAlpha;
		notifyValues();
	}

	public float getRenderAlpha() {
		return this.renderAlpha;
	}

	@Override
	public UIFrame getParent() {
		return this.parent;
	}

	@Override
	public void setParent(final UIFrame parent) {
		placesChanged();
		this.parent = parent;
		notifyWatcher();
	}

	@Override
	public boolean isVisibleOnScreen() {
		boolean visibleOnScreen = isVisible();
		UIFrame ancestor = this.parent;
		UIFrame frame = this;
		while (visibleOnScreen && (ancestor != null)
				&& !((frame instanceof AbstractRenderableFrame) && ((AbstractRenderableFrame) frame).standsAlone())) {
			visibleOnScreen &= ancestor.isVisible();
			frame = ancestor;
			ancestor = ancestor.getParent();
		}
		return visibleOnScreen;
	}

	protected abstract void internalRender(SpriteBatch batch, BitmapFont baseFont, GlyphLayout glyphLayout);

	@Override
	public UIFrame touchDown(final float screenX, final float screenY, final int button) {
		return null;
	}

	@Override
	public UIFrame touchUp(final float screenX, final float screenY, final int button) {
		return null;
	}

	@Override
	public UIFrame getFrameChildUnderMouse(final float screenX, final float screenY) {
		return null;
	}

	@Override
	public String getName() {
		return this.name;
	}

	public Rectangle getRenderBounds() {
		return this.renderBounds;
	}
}
