/*
 * Copyright (C) 2012 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.android.apps.markers;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.util.AttributeSet;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import org.dsandler.apps.markers.R;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

public class Slate extends View {

    static final boolean DEBUG = false;
    static final String TAG = "Slate";

    public static final boolean INVALIDATE_ALL_THE_THINGS = true;

    public static final int FLAG_DEBUG_STROKES = 1;
    public static final int FLAG_DEBUG_PRESSURE = 1 << 1;
    public static final int FLAG_DEBUG_INVALIDATES = 1 << 2;
    public static final int FLAG_DEBUG_TILES = 1 << 3;
    public static final int FLAG_DEBUG_EVERYTHING = ~0;

    public static final int MAX_POINTERS = 10;
    static final int DENSITY = 1;

    private static final int SMOOTHING_FILTER_WLEN = 6;
    private static final float SMOOTHING_FILTER_POS_DECAY = 0.65f;
    private static final float SMOOTHING_FILTER_PRESSURE_DECAY = 0.9f;

    private static final float INVALIDATE_PADDING = 4.0f;
    public static final boolean ASSUME_STYLUS_CALIBRATED = true;

    // Brush types
    public static final int TYPE_WHITEBOARD = 0;
    public static final int TYPE_FELTTIP = 1;
    public static final int TYPE_AIRBRUSH = 2;
    public static final int TYPE_FOUNTAIN_PEN = 3;
    public static final int TYPE_PENCIL = 4;
    public static final int TYPE_HIGHLIGHTER = 5;

    // Tool modes
    public static final int TOOL_BRUSH = 0;
    public static final int TOOL_ERASER = 1;
    public static final int TOOL_EYEDROPPER = 2;
    public static final int TOOL_PAN_ZOOM = 3;
    public static final int TOOL_FILL = 4;

    // Guides & Symmetry
    public static final int GUIDE_NONE = 0;
    public static final int GUIDE_DOT_GRID = 1;
    public static final int GUIDE_SQUARE_GRID = 2;
    public static final int GUIDE_THIRDS = 3;
    public static final int GUIDE_HEX_ISOMETRIC = 4;

    public static final int SYMMETRY_NONE = 0;
    public static final int SYMMETRY_VERTICAL = 1;
    public static final int SYMMETRY_HORIZONTAL = 2;
    public static final int SYMMETRY_QUADRANT = 3;

    public static final int SHAPE_CIRCLE = 0;
    public static final int SHAPE_SQUARE = 1;
    public static final int SHAPE_BITMAP_AIRBRUSH = 3;
    public static final int SHAPE_FOUNTAIN_PEN = 4;
    public static final int SHAPE_PENCIL = 5;
    public static final int SHAPE_HIGHLIGHTER = 6;

    public static final boolean STYLUS_BUTTON2_HAND = true;
    public static final boolean STYLUS_BUTTON3_ERASER = true;

    public interface SlateListener {
        void onStateChanged();
        void onColorSampled(int color, boolean finished);
        void onZoomChanged(float zoomScale);
        void onPressureTelemetry(float rawPressure, float adjustedPressure, int toolType);
        void onUserMessage(String message);
    }

    public interface ZoomController {
        void startZoom();
        void startTemporaryZoom(MotionEvent event);
        void stopZoom();
        boolean isZooming();
        boolean onZoomTouchEvent(MotionEvent event);
    }

    public static class LayerEntry {
        public final String id;
        public String name;
        public boolean visible = true;
        public boolean locked = false;
        public float opacity = 1.0f;
        public LayerBlendMode blendMode = LayerBlendMode.NORMAL;
        public TiledBitmapCanvas tiledCanvas;
        public Bitmap thumbnail;
        public long version = 1;

        public LayerEntry(String id, String name, TiledBitmapCanvas canvas) {
            this.id = id;
            this.name = name;
            this.tiledCanvas = canvas;
        }
    }

    public static class WipLayerSnapshot {
        public final String id;
        public final String name;
        public final boolean visible;
        public final boolean locked;
        public final float opacity;
        public final LayerBlendMode blendMode;
        public final Bitmap bitmap;

        public WipLayerSnapshot(String id, String name, boolean visible, boolean locked,
                                float opacity, LayerBlendMode blendMode, Bitmap bitmap) {
            this.id = id;
            this.name = name;
            this.visible = visible;
            this.locked = locked;
            this.opacity = opacity;
            this.blendMode = blendMode;
            this.bitmap = bitmap;
        }
    }

    public static class WipProjectSnapshot {
        public final int width;
        public final int height;
        public final PaperStyle paperStyle;
        public final CanvasGuide guide;
        public final int activeLayerIndex;
        public final List<WipLayerSnapshot> layers;

        public WipProjectSnapshot(int width, int height, PaperStyle paperStyle, CanvasGuide guide,
                                  int activeLayerIndex, List<WipLayerSnapshot> layers) {
            this.width = width;
            this.height = height;
            this.paperStyle = paperStyle;
            this.guide = guide;
            this.activeLayerIndex = activeLayerIndex;
            this.layers = layers;
        }
    }

    public static class RestoredLayerInput {
        public final String id;
        public final String name;
        public final boolean visible;
        public final boolean locked;
        public final float opacity;
        public final LayerBlendMode blendMode;
        public final Bitmap bitmap;

        public RestoredLayerInput(String id, String name, boolean visible, boolean locked,
                                  float opacity, LayerBlendMode blendMode, Bitmap bitmap) {
            this.id = id;
            this.name = name;
            this.visible = visible;
            this.locked = locked;
            this.opacity = opacity;
            this.blendMode = blendMode;
            this.bitmap = bitmap;
        }
    }

    private float mPressureExponent = 2.0f;
    private float mSmoothingLevel = 0.5f;
    private float mRadiusMin = 1f;
    private float mRadiusMax = 12f;
    private float mPenOpacity = 1.0f;
    private float mFillTolerance = 0.22f;
    private float mFillFeather = 0.75f;

    private int mPenColor = Color.BLACK;
    private int mPenType = TYPE_WHITEBOARD;
    private int mToolMode = TOOL_BRUSH;
    private int mSymmetryMode = SYMMETRY_NONE;
    private int mGuideMode = GUIDE_NONE;
    private PaperStyle mPaperStyle = PaperStyle.WHITE;

    private boolean mStylusOnlyMode = false;
    private boolean mTwoFingerGesturesEnabled = true;

    int mDebugFlags = 0;

    private final List<LayerEntry> mLayers = new ArrayList<>();
    private int mActiveLayerIndex = 0;
    private int mCanvasWidth = 0;
    private int mCanvasHeight = 0;
    private int mLayerCounter = 1;
    private int mMaxVersionsPerLayer = TiledBitmapCanvas.DEFAULT_NUM_VERSIONS;
    private int mMaxLayers = 8;

    private final Paint[] mDebugPaints = new Paint[10];
    private Bitmap mPendingPaintBitmap;
    private Runnable mPendingWipRestore;

    private Bitmap mAirbrushBits;
    private Rect mAirbrushBitsFrame;
    private Bitmap mFountainPenBits;
    private Rect mFountainPenBitsFrame;

    private PressureCooker mPressureCooker;
    private SlateListener mSlateListener;

    private boolean mZoomMode = false;
    private boolean mEmpty = true;

    private Paint mBlitPaint;
    private Paint mWorkspacePaint;
    private Paint mPaperPaint;
    private Paint mCheckerDarkPaint;
    private Paint mCheckerLightPaint;
    private Paint mPaperShadowPaint;
    private Paint mGuidePaint;
    private Paint mSymmetryPaint;
    private Paint mHoverPaint;
    private Paint mLayerBlendPaint;
    private Paint mLayerCopyPaint;

    // Cached guide overlay geometry
    private final Path mGuidePrimaryPath = new Path();
    private final Path mGuideSecondaryPath = new Path();
    private float[] mGuideDotPoints = null;
    private int mCachedGuideMode = -1;
    private int mCachedGuideWidth = 0;
    private int mCachedGuideHeight = 0;

    private Bitmap mCompositeBitmap;
    private Canvas mCompositeCanvas;
    private final Rect mDirtyCompositeRect = new Rect();
    private boolean mFullCompositeDirty = true;
    private final Rect mTmpSampleSrcRect = new Rect();
    private final Rect mTmpSampleDstRect = new Rect(0, 0, 1, 1);

    private final Matrix mZoomMatrix = new Matrix();
    private final Matrix mZoomMatrixInv = new Matrix();
    private float mPanX = 0f, mPanY = 0f;
    private int mMemClass;
    private boolean mLowMem;

    private int mLastButtons;
    private int mToolsInUse;
    private ZoomController mZoomController;
    private int mButtons;
    private long mLastFrameTime;
    private boolean mTemporaryEraserActive = false;

    // Hover cursor
    private float mHoverX = -1f, mHoverY = -1f;
    private boolean mHovering = false;

    // 1x1 sampler bitmap for eyedropper
    private Bitmap mSamplePixelBitmap;
    private Canvas mSamplePixelCanvas;

    // Two-finger pinch & tap gesture state
    private boolean mMultiFingerGesture = false;
    private boolean mSingleFingerPanning = false;
    private boolean mPinchDragging = false;
    private long mGestureStartTime = 0L;
    private int mMaxPointersInGesture = 0;
    private final float[] mPinchTouchPoint = new float[2];
    private final float[] mPinchTouchPointDoc = new float[2];
    private final float[] mPinchInitialPos = new float[2];
    private final Matrix mPinchInitialZoomMatrix = new Matrix();
    private double mPinchInitialSpan = 0.0;
    private int mTouchSlop = 16;

    // Random for pencil grain
    private final Random mGrainRandom = new Random();

    private class MarkersPlotter implements SpotFilter.Plotter {
        private final SpotFilter mCoordBuffer;
        private final SmoothStroker[] mRenderers = new SmoothStroker[4];
        private float mLastPressure = -1f;
        private int mLastTool = 0;
        final float[] mTmpPoint = new float[2];

        public MarkersPlotter() {
            final SharedPreferences prefs =
                    getContext().getSharedPreferences("Markers", Context.MODE_PRIVATE);
            final int wlen = prefs.getInt("smoothing_filter_wlen", SMOOTHING_FILTER_WLEN);
            final float posDecay = prefs.getFloat("smoothing_filter_pos_decay", SMOOTHING_FILTER_POS_DECAY);
            final float pressureDecay = prefs.getFloat("smoothing_filter_pressure_decay", SMOOTHING_FILTER_PRESSURE_DECAY);
            mCoordBuffer = new SpotFilter(wlen, posDecay, pressureDecay, this);
            for (int i = 0; i < mRenderers.length; i++) {
                mRenderers[i] = new SmoothStroker();
            }
        }

        public void setSmoothing(int wlen, float posDecay, float pressureDecay) {
            mCoordBuffer.setFilterParams(wlen, posDecay, pressureDecay);
        }

        @Override
        public void plot(Spot s) {
            TiledBitmapCanvas target = getActiveTiledCanvas();
            if (target == null) return;

            final float pressureNorm;
            if (ASSUME_STYLUS_CALIBRATED && s.tool == MotionEvent.TOOL_TYPE_STYLUS) {
                pressureNorm = clamp(0f, 1f, s.pressure);
            } else {
                pressureNorm = clamp(0f, 1f, mPressureCooker.getAdjustedPressure(s.pressure));
            }

            if (mSlateListener != null) {
                mSlateListener.onPressureTelemetry(s.pressure, pressureNorm, s.tool);
            }

            final float shaped = (float) Math.pow(pressureNorm, mPressureExponent);
            final float radius = lerp(mRadiusMin, mRadiusMax, shaped);

            mTmpPoint[0] = s.x - mPanX;
            mTmpPoint[1] = s.y - mPanY;
            mZoomMatrixInv.mapPoints(mTmpPoint);

            final float docX = mTmpPoint[0];
            final float docY = mTmpPoint[1];

            final RectF dirtyF = mRenderers[0].strokeTo(target, docX, docY, radius, pressureNorm);
            dirty(dirtyF);

            if (mSymmetryMode == SYMMETRY_VERTICAL || mSymmetryMode == SYMMETRY_QUADRANT) {
                final float mx = mCanvasWidth - docX;
                dirty(mRenderers[1].strokeTo(target, mx, docY, radius, pressureNorm));
            }
            if (mSymmetryMode == SYMMETRY_HORIZONTAL || mSymmetryMode == SYMMETRY_QUADRANT) {
                final float my = mCanvasHeight - docY;
                dirty(mRenderers[2].strokeTo(target, docX, my, radius, pressureNorm));
            }
            if (mSymmetryMode == SYMMETRY_QUADRANT) {
                final float mx = mCanvasWidth - docX;
                final float my = mCanvasHeight - docY;
                dirty(mRenderers[3].strokeTo(target, mx, my, radius, pressureNorm));
            }
        }

        public void setPenColor(int color) {
            for (SmoothStroker r : mRenderers) r.setPenColor(color);
        }

        public void setPenOpacity(float opacity) {
            for (SmoothStroker r : mRenderers) r.setPenOpacity(opacity);
        }

        public void setPenType(int shape) {
            for (SmoothStroker r : mRenderers) r.setPenType(shape);
        }

        public void finish(long time) {
            mLastPressure = -1f;
            mCoordBuffer.finish();
            for (SmoothStroker r : mRenderers) r.reset();
        }

        public void discardFilter() {
            mLastPressure = -1f;
            mCoordBuffer.clear();
            for (SmoothStroker r : mRenderers) r.reset();
        }

        public void add(Spot s) {
            mCoordBuffer.add(s);
            mLastPressure = s.pressure;
            mLastTool = s.tool;
        }

        public float getLastPressure() {
            return mLastPressure;
        }

        public int getLastTool() {
            return mLastTool;
        }
    }

    private class SmoothStroker {
        private float mLastX = 0, mLastY = 0, mLastR = -1;
        private int mPenColor = Color.BLACK;
        private int mPenType = TYPE_WHITEBOARD;
        private float mOpacity = 1.0f;
        private int mShape = SHAPE_CIRCLE;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int mBaseInkDensity = 0xff;

        private void refreshPaint() {
            if (mPenColor == 0) {
                mPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
                mPaint.setColor(Color.BLACK);
                mPaint.setAlpha(Math.max(10, Math.round(255f * mOpacity)));
                mPaint.setColorFilter(null);
            } else {
                mPaint.setXfermode(null);
                mPaint.setColor(Color.BLACK);
                int alpha = Math.max(2, Math.round(mBaseInkDensity * mOpacity));
                mPaint.setAlpha(alpha);
                mPaint.setColorFilter(new PorterDuffColorFilter(mPenColor, PorterDuff.Mode.SRC_ATOP));
            }
        }

        public void setPenColor(int color) {
            mPenColor = color;
            refreshPaint();
        }

        public void setPenOpacity(float opacity) {
            mOpacity = clamp(0.05f, 1.0f, opacity);
            refreshPaint();
        }

        public void setPenType(int type) {
            mPenType = type;
            switch (type) {
                case TYPE_FELTTIP:
                    mShape = SHAPE_CIRCLE;
                    mBaseInkDensity = 0x16;
                    break;
                case TYPE_AIRBRUSH:
                    mShape = SHAPE_BITMAP_AIRBRUSH;
                    mBaseInkDensity = 0x70;
                    break;
                case TYPE_FOUNTAIN_PEN:
                    mShape = SHAPE_FOUNTAIN_PEN;
                    mBaseInkDensity = 0xff;
                    break;
                case TYPE_PENCIL:
                    mShape = SHAPE_PENCIL;
                    mBaseInkDensity = 0xb8;
                    break;
                case TYPE_HIGHLIGHTER:
                    mShape = SHAPE_HIGHLIGHTER;
                    mBaseInkDensity = 0x26;
                    break;
                case TYPE_WHITEBOARD:
                default:
                    mShape = SHAPE_CIRCLE;
                    mBaseInkDensity = 0xff;
                    break;
            }
            refreshPaint();
        }

        public void reset() {
            mLastX = mLastY = 0;
            mLastR = -1;
        }

        final float dist(float x1, float y1, float x2, float y2) {
            x2 -= x1;
            y2 -= y1;
            return (float) Math.sqrt(x2 * x2 + y2 * y2);
        }

        private final RectF tmpRF = new RectF();

        final void drawStrokePoint(CanvasLite c, float x, float y, float r, float pressureNorm, RectF dirty) {
            switch (mShape) {
                case SHAPE_SQUARE:
                    c.drawRect(x - r, y - r, x + r, y + r, mPaint);
                    dirty.union(x - r, y - r, x + r, y + r);
                    break;
                case SHAPE_HIGHLIGHTER: {
                    float hw = r * 0.45f;
                    float hh = r * 1.15f;
                    c.drawRect(x - hw, y - hh, x + hw, y + hh, mPaint);
                    dirty.union(x - hw, y - hh, x + hw, y + hh);
                    break;
                }
                case SHAPE_PENCIL: {
                    if (mPenColor == 0) {
                        c.drawCircle(x, y, r, mPaint);
                    } else {
                        int savedAlpha = mPaint.getAlpha();
                        int pAlpha = Math.max(12, Math.round(savedAlpha * (0.35f + 0.65f * pressureNorm)));
                        mPaint.setAlpha(pAlpha);
                        float jx = (mGrainRandom.nextFloat() - 0.5f) * Math.min(r * 0.6f, 2.2f);
                        float jy = (mGrainRandom.nextFloat() - 0.5f) * Math.min(r * 0.6f, 2.2f);
                        c.drawCircle(x + jx, y + jy, Math.max(0.6f, r * 0.85f), mPaint);
                        mPaint.setAlpha(savedAlpha);
                    }
                    dirty.union(x - r - 2f, y - r - 2f, x + r + 2f, y + r + 2f);
                    break;
                }
                case SHAPE_BITMAP_AIRBRUSH:
                    tmpRF.set(x - r, y - r, x + r, y + r);
                    if (mAirbrushBits != null && mAirbrushBitsFrame != null) {
                        c.drawBitmap(mAirbrushBits, mAirbrushBitsFrame, tmpRF, mPaint);
                    } else {
                        c.drawCircle(x, y, r, mPaint);
                    }
                    dirty.union(x - r, y - r, x + r, y + r);
                    break;
                case SHAPE_FOUNTAIN_PEN:
                    tmpRF.set(x - r, y - r, x + r, y + r);
                    if (mFountainPenBits != null && mFountainPenBitsFrame != null) {
                        c.drawBitmap(mFountainPenBits, mFountainPenBitsFrame, tmpRF, mPaint);
                    } else {
                        c.drawCircle(x, y, r, mPaint);
                    }
                    dirty.union(x - r, y - r, x + r, y + r);
                    break;
                case SHAPE_CIRCLE:
                default:
                    c.drawCircle(x, y, r, mPaint);
                    dirty.union(x - r, y - r, x + r, y + r);
                    break;
            }
        }

        private final RectF tmpDirtyRectF = new RectF();

        public RectF strokeTo(CanvasLite c, float x, float y, float r, float pressureNorm) {
            final RectF dirty = tmpDirtyRectF;
            dirty.setEmpty();

            if (mLastR < 0) {
                drawStrokePoint(c, x, y, r, pressureNorm, dirty);
            } else {
                float lastLen = dist(mLastX, mLastY, x, y);
                float d = 0;
                while (d <= lastLen) {
                    float frac = d == 0 || lastLen == 0 ? 0 : (d / lastLen);
                    float ri = lerp(mLastR, r, frac);
                    float xi = lerp(mLastX, x, frac);
                    float yi = lerp(mLastY, y, frac);
                    drawStrokePoint(c, xi, yi, ri, pressureNorm, dirty);

                    final float minStep = 1f;
                    final float thresh = 16f;
                    final float slope = 0.1f;
                    if (ri <= thresh) {
                        d += minStep;
                    } else {
                        d += Math.sqrt(slope * Math.pow(ri - thresh, 2) + minStep);
                    }
                }
            }

            mLastX = x;
            mLastY = y;
            mLastR = r;
            return dirty;
        }
    }

    private MarkersPlotter[] mStrokes;
    private final int[] mSlotPointerIds = new int[MAX_POINTERS];
    private final Spot mTmpSpot = new Spot();
    private static final Paint sBitmapPaint =
            new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);

    public Slate(Context c, AttributeSet as) {
        super(c, as);
        init();
    }

    public Slate(Context c) {
        super(c);
        init();
    }

    private void init() {
        mEmpty = true;
        mTouchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();

        final ActivityManager am =
                (ActivityManager) getContext().getSystemService(Context.ACTIVITY_SERVICE);
        mMemClass = am != null ? am.getLargeMemoryClass() : 128;
        mLowMem = (mMemClass <= 64);
        mMaxLayers = mLowMem ? 4 : 8;

        final Resources res = getContext().getResources();
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inPreferredConfig = Bitmap.Config.ALPHA_8;
        if (mLowMem) {
            opts.inSampleSize = 4;
        }
        mAirbrushBits = BitmapFactory.decodeResource(res, R.drawable.airbrush_light, opts);
        if (mAirbrushBits != null) {
            mAirbrushBitsFrame = new Rect(0, 0, mAirbrushBits.getWidth(), mAirbrushBits.getHeight());
        }
        mFountainPenBits = BitmapFactory.decodeResource(res, R.drawable.fountainpen, opts);
        if (mFountainPenBits != null) {
            mFountainPenBitsFrame = new Rect(0, 0, mFountainPenBits.getWidth(), mFountainPenBits.getHeight());
        }

        mStrokes = new MarkersPlotter[MAX_POINTERS];
        for (int i = 0; i < mStrokes.length; i++) {
            mStrokes[i] = new MarkersPlotter();
            mSlotPointerIds[i] = -1;
        }

        mPressureCooker = new PressureCooker(getContext());

        setFocusable(true);
        setLayerType(View.LAYER_TYPE_HARDWARE, null);

        mWorkspacePaint = new Paint();
        mWorkspacePaint.setColor(0xFF101218);

        mPaperShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mPaperShadowPaint.setColor(0x45000000);

        mPaperPaint = new Paint();
        mPaperPaint.setColor(mPaperStyle.getArgb());

        mCheckerDarkPaint = new Paint();
        mCheckerDarkPaint.setColor(0xFFCCCCCC);
        mCheckerLightPaint = new Paint();
        mCheckerLightPaint.setColor(0xFFFFFFFF);

        mGuidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mGuidePaint.setColor(0x2864748B);
        mGuidePaint.setStrokeWidth(1.5f);

        mSymmetryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mSymmetryPaint.setColor(0x8838BDF8);
        mSymmetryPaint.setStrokeWidth(2f);
        mSymmetryPaint.setStyle(Paint.Style.STROKE);
        mSymmetryPaint.setPathEffect(new DashPathEffect(new float[]{12f, 10f}, 0f));

        mHoverPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mHoverPaint.setColor(0x9938BDF8);
        mHoverPaint.setStyle(Paint.Style.STROKE);
        mHoverPaint.setStrokeWidth(2f);

        mBlitPaint = new Paint();
        mLayerBlendPaint = new Paint();
        mLayerCopyPaint = new Paint();

        mSamplePixelBitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
        mSamplePixelCanvas = new Canvas(mSamplePixelBitmap);

        for (int i = 0; i < mDebugPaints.length; i++) {
            mDebugPaints[i] = new Paint();
        }
        mDebugPaints[4].setStyle(Paint.Style.FILL);
        mDebugPaints[4].setARGB(255, 160, 170, 185);
        mDebugPaints[4].setTextSize(res.getDisplayMetrics().density * 14);
        mDebugPaints[4].setTypeface(Typeface.create("sans-serif-condensed", Typeface.NORMAL));
    }

    public void setSlateListener(SlateListener listener) {
        mSlateListener = listener;
        notifyStateChanged();
    }

    private void notifyStateChanged() {
        if (mSlateListener != null) {
            mSlateListener.onStateChanged();
        }
    }

    private void notifyMessage(String msg) {
        if (mSlateListener != null) {
            mSlateListener.onUserMessage(msg);
        }
    }

    public boolean isEmpty() {
        return mEmpty;
    }

    public int getCanvasWidth() {
        return mCanvasWidth;
    }

    public int getCanvasHeight() {
        return mCanvasHeight;
    }

    public int getMaxLayers() {
        return mMaxLayers;
    }

    public void setZoomController(ZoomController zc) {
        mZoomController = zc;
    }

    public void resetZoom() {
        fitToViewport();
    }

    public void fitToViewport() {
        final int vw = getWidth();
        final int vh = getHeight();
        if (vw <= 0 || vh <= 0 || mCanvasWidth <= 0 || mCanvasHeight <= 0) {
            mPanX = 0f;
            mPanY = 0f;
            mZoomMatrix.reset();
            mZoomMatrixInv.reset();
            invalidate();
            if (mSlateListener != null) mSlateListener.onZoomChanged(1f);
            return;
        }

        if (mCanvasWidth == vw && mCanvasHeight == vh) {
            mPanX = 0f;
            mPanY = 0f;
            final Matrix m = new Matrix();
            m.postScale(1f / DENSITY, 1f / DENSITY);
            setZoom(m);
        } else {
            float margin = 32f * getResources().getDisplayMetrics().density;
            float availW = Math.max(100f, vw - margin);
            float availH = Math.max(100f, vh - margin);
            float scale = Math.min(availW / mCanvasWidth, availH / mCanvasHeight);
            scale = clamp(0.15f, 1.0f, scale);
            final Matrix m = new Matrix();
            m.postScale(scale, scale);
            setZoom(m);
            mPanX = (vw - mCanvasWidth * scale) * 0.5f;
            mPanY = (vh - mCanvasHeight * scale) * 0.5f;
        }
        invalidate();
    }

    public void setZoomPosNoInval(float x, float y) {
        mPanX = x;
        mPanY = y;
    }

    public void setZoomPosNoInval(float[] pos) {
        setZoomPosNoInval(pos[0], pos[1]);
    }

    public void setZoomPos(float x, float y) {
        setZoomPosNoInval(x, y);
        invalidate();
    }

    public void setZoomPos(float[] pos) {
        setZoomPosNoInval(pos[0], pos[1]);
        invalidate();
    }

    public float[] getZoomPos(float[] pos) {
        if (pos == null) pos = new float[2];
        pos[0] = mPanX;
        pos[1] = mPanY;
        return pos;
    }

    public float getZoomPosX() {
        return mPanX;
    }

    public float getZoomPosY() {
        return mPanY;
    }

    public Matrix getZoom() {
        return mZoomMatrix;
    }

    public Matrix getZoomInv() {
        return mZoomMatrixInv;
    }

    public float getZoomScale() {
        return getScale(mZoomMatrix);
    }

    public void setZoom(Matrix m) {
        mZoomMatrix.set(m);
        mZoomMatrix.invert(mZoomMatrixInv);
        if (mSlateListener != null) {
            mSlateListener.onZoomChanged(getScale(mZoomMatrix));
        }
    }

    public void setPenSize(float min, float max) {
        mRadiusMin = Math.max(0.25f, min * 0.5f);
        mRadiusMax = Math.max(mRadiusMin, max * 0.5f);
        invalidate();
    }

    public void setPenOpacity(float opacity) {
        mPenOpacity = clamp(0.05f, 1.0f, opacity);
        for (MarkersPlotter plotter : mStrokes) {
            plotter.setPenOpacity(mPenOpacity);
        }
    }

    public void setPressureExponent(float exponent) {
        mPressureExponent = clamp(0.5f, 3.0f, exponent);
    }

    public float getPressureExponent() {
        return mPressureExponent;
    }

    public void setSmoothingLevel(float level) {
        mSmoothingLevel = clamp(0f, 1f, level);
        int wlen = Math.max(1, Math.round(1 + mSmoothingLevel * 9f));
        float posDecay = 0.35f + mSmoothingLevel * 0.50f;
        float pressureDecay = 0.60f + mSmoothingLevel * 0.35f;
        for (MarkersPlotter plotter : mStrokes) {
            plotter.setSmoothing(wlen, posDecay, pressureDecay);
        }
    }

    public float getSmoothingLevel() {
        return mSmoothingLevel;
    }

    public void recalibrateFingerPressure() {
        mPressureCooker.setPressureRange(0.2f, 0.9f);
        mPressureCooker.setFirstRun(true);
        notifyMessage("Finger pressure calibration reset");
    }

    public void setStylusOnlyMode(boolean enabled) {
        mStylusOnlyMode = enabled;
    }

    public boolean isStylusOnlyMode() {
        return mStylusOnlyMode;
    }

    public void setTwoFingerGesturesEnabled(boolean enabled) {
        mTwoFingerGesturesEnabled = enabled;
    }

    public boolean isTwoFingerGesturesEnabled() {
        return mTwoFingerGesturesEnabled;
    }

    public void setToolMode(int toolMode) {
        if (mToolMode == toolMode) return;
        mToolMode = toolMode;
        if (toolMode == TOOL_PAN_ZOOM) {
            if (mZoomController != null) mZoomController.startZoom();
        } else {
            if (mZoomController != null) mZoomController.stopZoom();
        }
        applyActiveBrushToPlotters();
        invalidate();
    }

    public int getToolMode() {
        return mToolMode;
    }

    public void setFillTolerance(float tolerance) {
        mFillTolerance = clamp(0.05f, 0.85f, tolerance);
    }

    public float getFillTolerance() {
        return mFillTolerance;
    }

    public void setFillFeather(float feather) {
        mFillFeather = clamp(0.0f, 1.0f, feather);
    }

    public float getFillFeather() {
        return mFillFeather;
    }

    public void setSymmetryMode(int mode) {
        mSymmetryMode = mode;
        invalidate();
    }

    public void setGuideMode(int mode) {
        mGuideMode = mode;
        invalidate();
    }

    public PaperStyle getPaperStyle() {
        return mPaperStyle;
    }

    public void setPaperStyle(PaperStyle style) {
        mPaperStyle = style;
        mPaperPaint.setColor(style.getArgb());
        invalidate();
    }

    public void setDrawingBackground(int color) {
        for (PaperStyle ps : PaperStyle.getEntries()) {
            if (ps.getArgb() == color) {
                setPaperStyle(ps);
                return;
            }
        }
        mPaperPaint.setColor(color);
        invalidate();
    }

    public void setPenColor(int color) {
        mPenColor = color;
        applyActiveBrushToPlotters();
    }

    public void setPenType(int shape) {
        mPenType = shape;
        for (MarkersPlotter plotter : mStrokes) {
            plotter.setPenType(shape);
        }
        applyActiveBrushToPlotters();
    }

    private void applyActiveBrushToPlotters() {
        int effectiveColor = (mToolMode == TOOL_ERASER || mTemporaryEraserActive) ? 0 : mPenColor;
        for (MarkersPlotter plotter : mStrokes) {
            plotter.setPenType(mPenType);
            plotter.setPenOpacity(mPenOpacity);
            plotter.setPenColor(effectiveColor);
        }
    }

    private TiledBitmapCanvas createTiledCanvasForLayer(int w, int h, Bitmap initialBitmap) {
        final int bytesPerCanvas = w * h * 4;
        int numVersions = TiledBitmapCanvas.DEFAULT_NUM_VERSIONS;
        final int memCeiling = Math.max(64, mMemClass) * 1024 * 1024;
        int safeDivisor = Math.max(2, mLayers.size() + 2);
        int maxAllowed = (memCeiling / safeDivisor) / Math.max(1, bytesPerCanvas);
        if (maxAllowed < numVersions) {
            numVersions = Math.max(3, maxAllowed);
        }
        if (mLowMem) {
            numVersions = Math.min(numVersions, 6);
        }
        mMaxVersionsPerLayer = numVersions;
        if (initialBitmap != null) {
            Bitmap scaled = initialBitmap;
            if (initialBitmap.getWidth() != w || initialBitmap.getHeight() != h) {
                scaled = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(scaled);
                Matrix m = new Matrix();
                RectF src = new RectF(0, 0, initialBitmap.getWidth(), initialBitmap.getHeight());
                RectF dst = new RectF(0, 0, w, h);
                m.setRectToRect(src, dst, Matrix.ScaleToFit.CENTER);
                c.drawBitmap(initialBitmap, m, sBitmapPaint);
            }
            return new TiledBitmapCanvas(scaled, TiledBitmapCanvas.DEFAULT_TILE_SIZE, numVersions);
        }
        return new TiledBitmapCanvas(w, h, Bitmap.Config.ARGB_8888, TiledBitmapCanvas.DEFAULT_TILE_SIZE, numVersions);
    }

    private LayerEntry getActiveLayer() {
        if (mLayers.isEmpty()) return null;
        int idx = Math.max(0, Math.min(mActiveLayerIndex, mLayers.size() - 1));
        return mLayers.get(idx);
    }

    private TiledBitmapCanvas getActiveTiledCanvas() {
        LayerEntry layer = getActiveLayer();
        return layer != null ? layer.tiledCanvas : null;
    }

    private void updateThumbnail(LayerEntry layer) {
        if (layer == null || layer.tiledCanvas == null || mCanvasWidth <= 0 || mCanvasHeight <= 0) return;
        final int thumbSize = 96;
        if (layer.thumbnail == null || layer.thumbnail.isRecycled()) {
            layer.thumbnail = Bitmap.createBitmap(thumbSize, thumbSize, Bitmap.Config.ARGB_8888);
        }
        layer.thumbnail.eraseColor(Color.TRANSPARENT);
        Canvas c = new Canvas(layer.thumbnail);
        float scale = Math.min((float) thumbSize / mCanvasWidth, (float) thumbSize / mCanvasHeight);
        float dx = (thumbSize - mCanvasWidth * scale) * 0.5f;
        float dy = (thumbSize - mCanvasHeight * scale) * 0.5f;
        c.save();
        c.translate(dx, dy);
        c.scale(scale, scale);
        layer.tiledCanvas.drawTo(c, 0, 0, sBitmapPaint, false);
        c.restore();
        layer.version++;
    }

    public List<LayerUiState> getLayerUiStates() {
        List<LayerUiState> result = new ArrayList<>(mLayers.size());
        for (LayerEntry entry : mLayers) {
            result.add(new LayerUiState(
                    entry.id,
                    entry.name,
                    entry.visible,
                    entry.locked,
                    entry.opacity,
                    entry.blendMode,
                    entry.thumbnail,
                    entry.version
            ));
        }
        return result;
    }

    public int getActiveLayerIndex() {
        return mActiveLayerIndex;
    }

    public boolean addLayer(String name, Bitmap initialBitmap) {
        if (mCanvasWidth <= 0 || mCanvasHeight <= 0) return false;
        if (mLayers.size() >= mMaxLayers) {
            notifyMessage("Maximum " + mMaxLayers + " layers reached");
            return false;
        }
        commitStroke();
        mLayerCounter++;
        String layerName = (name != null && !name.trim().isEmpty()) ? name : ("Layer " + mLayerCounter);
        TiledBitmapCanvas tbc = createTiledCanvasForLayer(mCanvasWidth, mCanvasHeight, initialBitmap);
        LayerEntry entry = new LayerEntry(UUID.randomUUID().toString(), layerName, tbc);
        updateThumbnail(entry);
        int insertIndex = mLayers.isEmpty() ? 0 : Math.min(mLayers.size(), mActiveLayerIndex + 1);
        mLayers.add(insertIndex, entry);
        mActiveLayerIndex = insertIndex;
        if (initialBitmap != null) mEmpty = false;
        invalidateCompositeFull();
        invalidate();
        notifyStateChanged();
        return true;
    }

    public boolean duplicateActiveLayer() {
        LayerEntry active = getActiveLayer();
        if (active == null || active.tiledCanvas == null) return false;
        if (mLayers.size() >= mMaxLayers) {
            notifyMessage("Maximum " + mMaxLayers + " layers reached");
            return false;
        }
        commitStroke();
        Bitmap copy = active.tiledCanvas.toBitmap();
        mLayerCounter++;
        TiledBitmapCanvas tbc = createTiledCanvasForLayer(mCanvasWidth, mCanvasHeight, copy);
        copy.recycle();
        LayerEntry entry = new LayerEntry(UUID.randomUUID().toString(), active.name + " Copy", tbc);
        entry.opacity = active.opacity;
        entry.blendMode = active.blendMode;
        entry.visible = active.visible;
        updateThumbnail(entry);
        int insertIndex = Math.min(mLayers.size(), mActiveLayerIndex + 1);
        mLayers.add(insertIndex, entry);
        mActiveLayerIndex = insertIndex;
        invalidateCompositeFull();
        invalidate();
        notifyStateChanged();
        return true;
    }

    public boolean deleteLayer(int index) {
        if (mLayers.size() <= 1 || index < 0 || index >= mLayers.size()) {
            notifyMessage("Cannot delete the last layer");
            return false;
        }
        commitStroke();
        LayerEntry removed = mLayers.remove(index);
        if (removed.tiledCanvas != null) removed.tiledCanvas.recycleBitmaps();
        if (removed.thumbnail != null && !removed.thumbnail.isRecycled()) removed.thumbnail.recycle();
        if (mActiveLayerIndex >= mLayers.size()) {
            mActiveLayerIndex = mLayers.size() - 1;
        } else if (mActiveLayerIndex > index) {
            mActiveLayerIndex--;
        }
        invalidateCompositeFull();
        invalidate();
        notifyStateChanged();
        return true;
    }

    public boolean mergeLayerDown(int index) {
        if (index <= 0 || index >= mLayers.size()) return false;
        LayerEntry top = mLayers.get(index);
        LayerEntry bottom = mLayers.get(index - 1);
        if (bottom.locked) {
            notifyMessage("Unlock the lower layer before merging");
            return false;
        }
        commitStroke();
        Bitmap topBmp = top.tiledCanvas.toBitmap();
        Paint p = new Paint();
        p.setAlpha(Math.round(top.opacity * 255f));
        p.setXfermode(new PorterDuffXfermode(top.blendMode.getPorterDuffMode()));
        bottom.tiledCanvas.drawBitmap(topBmp, new Matrix(), p);
        bottom.tiledCanvas.commit();
        topBmp.recycle();
        updateThumbnail(bottom);

        mLayers.remove(index);
        if (top.tiledCanvas != null) top.tiledCanvas.recycleBitmaps();
        if (top.thumbnail != null && !top.thumbnail.isRecycled()) top.thumbnail.recycle();
        mActiveLayerIndex = index - 1;
        invalidateCompositeFull();
        invalidate();
        notifyStateChanged();
        return true;
    }

    public void moveLayer(int fromIndex, int toIndex) {
        if (fromIndex < 0 || fromIndex >= mLayers.size() || toIndex < 0 || toIndex >= mLayers.size() || fromIndex == toIndex) {
            return;
        }
        LayerEntry item = mLayers.remove(fromIndex);
        mLayers.add(toIndex, item);
        if (mActiveLayerIndex == fromIndex) {
            mActiveLayerIndex = toIndex;
        } else if (fromIndex < mActiveLayerIndex && toIndex >= mActiveLayerIndex) {
            mActiveLayerIndex--;
        } else if (fromIndex > mActiveLayerIndex && toIndex <= mActiveLayerIndex) {
            mActiveLayerIndex++;
        }
        invalidateCompositeFull();
        invalidate();
        notifyStateChanged();
    }

    public void selectLayer(int index) {
        if (index < 0 || index >= mLayers.size()) return;
        commitStroke();
        mActiveLayerIndex = index;
        notifyStateChanged();
    }

    public void setLayerVisible(int index, boolean visible) {
        if (index < 0 || index >= mLayers.size()) return;
        mLayers.get(index).visible = visible;
        invalidateCompositeFull();
        invalidate();
        notifyStateChanged();
    }

    public void setLayerLocked(int index, boolean locked) {
        if (index < 0 || index >= mLayers.size()) return;
        mLayers.get(index).locked = locked;
        notifyStateChanged();
    }

    public void setLayerOpacity(int index, float opacity) {
        if (index < 0 || index >= mLayers.size()) return;
        mLayers.get(index).opacity = clamp(0f, 1f, opacity);
        invalidateCompositeFull();
        invalidate();
        notifyStateChanged();
    }

    public void setLayerBlendMode(int index, LayerBlendMode mode) {
        if (index < 0 || index >= mLayers.size()) return;
        mLayers.get(index).blendMode = mode;
        invalidateCompositeFull();
        invalidate();
        notifyStateChanged();
    }

    public void renameLayer(int index, String name) {
        if (index < 0 || index >= mLayers.size() || name == null || name.trim().isEmpty()) return;
        mLayers.get(index).name = name.trim();
        notifyStateChanged();
    }

    public boolean canUndo() {
        TiledBitmapCanvas active = getActiveTiledCanvas();
        return active != null && active.canUndo();
    }

    public boolean canRedo() {
        TiledBitmapCanvas active = getActiveTiledCanvas();
        return active != null && active.canRedo();
    }

    public void recycle() {
        for (LayerEntry entry : mLayers) {
            if (entry.tiledCanvas != null) entry.tiledCanvas.recycleBitmaps();
            if (entry.thumbnail != null && !entry.thumbnail.isRecycled()) entry.thumbnail.recycle();
        }
        mLayers.clear();
        if (mCompositeBitmap != null && !mCompositeBitmap.isRecycled()) {
            mCompositeBitmap.recycle();
        }
        mCompositeBitmap = null;
        mCompositeCanvas = null;
        invalidateCompositeFull();
    }

    public void clear() {
        LayerEntry active = getActiveLayer();
        if (active == null || active.tiledCanvas == null) {
            if (mPendingPaintBitmap != null) {
                mPendingPaintBitmap.recycle();
                mPendingPaintBitmap = null;
            }
            mEmpty = true;
            fitToViewport();
            notifyStateChanged();
            return;
        }
        if (active.locked) {
            notifyMessage("Active layer is locked");
            return;
        }
        commitStroke();
        active.tiledCanvas.drawColor(0x00000000, PorterDuff.Mode.SRC);
        active.tiledCanvas.commit();
        updateThumbnail(active);
        invalidateCompositeFull();
        invalidate();
        notifyStateChanged();
    }

    public void createNewCanvas(int targetWidth, int targetHeight, PaperStyle paperStyle) {
        recycle();
        mCanvasWidth = Math.max(256, targetWidth);
        mCanvasHeight = Math.max(256, targetHeight);
        mLayerCounter = 1;
        mPaperStyle = paperStyle;
        mPaperPaint.setColor(paperStyle.getArgb());

        TiledBitmapCanvas base = createTiledCanvasForLayer(mCanvasWidth, mCanvasHeight, null);
        LayerEntry layer1 = new LayerEntry(UUID.randomUUID().toString(), "Layer 1", base);
        updateThumbnail(layer1);
        mLayers.add(layer1);
        mActiveLayerIndex = 0;
        mEmpty = true;
        invalidateCompositeFull();
        fitToViewport();
        invalidate();
        notifyStateChanged();
    }

    public int getDebugFlags() {
        return mDebugFlags;
    }

    public void setDebugFlags(int f) {
        if (f != mDebugFlags) {
            mDebugFlags = f;
            for (LayerEntry entry : mLayers) {
                if (entry.tiledCanvas != null) {
                    entry.tiledCanvas.setDebug(0 != (f & FLAG_DEBUG_TILES));
                }
            }
            invalidateCompositeFull();
            invalidate();
        }
    }

    public void commitStroke() {
        LayerEntry active = getActiveLayer();
        if (active == null || active.tiledCanvas == null) return;
        active.tiledCanvas.commit();
        updateThumbnail(active);
        notifyStateChanged();
    }

    public void undo() {
        LayerEntry active = getActiveLayer();
        if (active == null || active.tiledCanvas == null) return;
        if (active.tiledCanvas.step(-1)) {
            updateThumbnail(active);
            invalidateCompositeFull();
            invalidate();
            notifyStateChanged();
        }
    }

    public void redo() {
        LayerEntry active = getActiveLayer();
        if (active == null || active.tiledCanvas == null) return;
        if (active.tiledCanvas.step(+1)) {
            updateThumbnail(active);
            invalidateCompositeFull();
            invalidate();
            notifyStateChanged();
        }
    }

    public void paintBitmap(Bitmap b) {
        paintBitmap(b, false);
    }

    public void paintBitmap(Bitmap b, boolean asNewLayer) {
        if (b == null) return;
        if (mLayers.isEmpty()) {
            mPendingPaintBitmap = b;
            return;
        }
        if (asNewLayer && mLayers.size() < mMaxLayers) {
            addLayer("Imported Image", b);
            mEmpty = false;
            return;
        }
        LayerEntry active = getActiveLayer();
        if (active == null || active.tiledCanvas == null) return;
        if (active.locked) {
            notifyMessage("Active layer is locked");
            return;
        }
        commitStroke();
        Matrix m = new Matrix();
        RectF s = new RectF(0, 0, b.getWidth(), b.getHeight());
        RectF d = new RectF(0, 0, active.tiledCanvas.getWidth(), active.tiledCanvas.getHeight());
        m.setRectToRect(s, d, Matrix.ScaleToFit.CENTER);
        active.tiledCanvas.drawBitmap(b, m, sBitmapPaint);
        active.tiledCanvas.commit();
        updateThumbnail(active);
        mEmpty = false;
        invalidateCompositeFull();
        invalidate();
        notifyStateChanged();
    }

    public WipProjectSnapshot exportWipSnapshot() {
        if (mLayers.isEmpty() || mCanvasWidth <= 0 || mCanvasHeight <= 0) return null;
        commitStroke();
        List<WipLayerSnapshot> list = new ArrayList<>(mLayers.size());
        for (LayerEntry entry : mLayers) {
            Bitmap bmp = entry.tiledCanvas.toBitmap();
            list.add(new WipLayerSnapshot(
                    entry.id,
                    entry.name,
                    entry.visible,
                    entry.locked,
                    entry.opacity,
                    entry.blendMode,
                    bmp
            ));
        }
        return new WipProjectSnapshot(
                mCanvasWidth,
                mCanvasHeight,
                mPaperStyle,
                CanvasGuide.fromId(mGuideMode),
                mActiveLayerIndex,
                list
        );
    }

    public void restoreWipProject(final int width, final int height, final PaperStyle paperStyle,
                                  final CanvasGuide guide, final int activeIndex,
                                  final List<RestoredLayerInput> restoredLayers) {
        if (restoredLayers == null || restoredLayers.isEmpty()) return;
        if (getWidth() <= 0 || getHeight() <= 0) {
            mPendingWipRestore = () -> restoreWipProject(width, height, paperStyle, guide, activeIndex, restoredLayers);
            return;
        }
        recycle();
        mCanvasWidth = Math.max(256, width);
        mCanvasHeight = Math.max(256, height);
        mPaperStyle = paperStyle != null ? paperStyle : PaperStyle.WHITE;
        mPaperPaint.setColor(mPaperStyle.getArgb());
        mGuideMode = guide != null ? guide.getId() : GUIDE_NONE;

        for (RestoredLayerInput input : restoredLayers) {
            TiledBitmapCanvas tbc = createTiledCanvasForLayer(mCanvasWidth, mCanvasHeight, input.bitmap);
            LayerEntry entry = new LayerEntry(input.id, input.name, tbc);
            entry.visible = input.visible;
            entry.locked = input.locked;
            entry.opacity = input.opacity;
            entry.blendMode = input.blendMode;
            updateThumbnail(entry);
            mLayers.add(entry);
            if (input.bitmap != null && !input.bitmap.isRecycled()) {
                input.bitmap.recycle();
            }
        }
        mLayerCounter = mLayers.size();
        mActiveLayerIndex = Math.max(0, Math.min(activeIndex, mLayers.size() - 1));
        mEmpty = false;
        invalidateCompositeFull();
        fitToViewport();
        invalidate();
        notifyStateChanged();
    }

    private void ensureCompositeBuffer() {
        if (mCanvasWidth <= 0 || mCanvasHeight <= 0) return;
        if (mCompositeBitmap != null && !mCompositeBitmap.isRecycled()
                && mCompositeBitmap.getWidth() == mCanvasWidth
                && mCompositeBitmap.getHeight() == mCanvasHeight) {
            return;
        }
        if (mCompositeBitmap != null && !mCompositeBitmap.isRecycled()) {
            mCompositeBitmap.recycle();
        }
        mCompositeBitmap = Bitmap.createBitmap(mCanvasWidth, mCanvasHeight, Bitmap.Config.ARGB_8888);
        mCompositeCanvas = new Canvas(mCompositeBitmap);
        invalidateCompositeFull();
    }

    private void invalidateCompositeFull() {
        mFullCompositeDirty = true;
        mDirtyCompositeRect.setEmpty();
    }

    private void invalidateCompositeRect(RectF r) {
        if (r == null || r.isEmpty() || mFullCompositeDirty) return;
        final float pad = INVALIDATE_PADDING + 2f;
        int left = Math.max(0, (int) Math.floor(r.left - pad));
        int top = Math.max(0, (int) Math.floor(r.top - pad));
        int right = Math.min(mCanvasWidth, (int) Math.ceil(r.right + pad));
        int bottom = Math.min(mCanvasHeight, (int) Math.ceil(r.bottom + pad));
        if (left < right && top < bottom) {
            mDirtyCompositeRect.union(left, top, right, bottom);
        }
    }

    private void syncCompositeBuffer() {
        if (mCanvasWidth <= 0 || mCanvasHeight <= 0 || mLayers.isEmpty()) return;
        ensureCompositeBuffer();
        if (mCompositeBitmap == null || mCompositeCanvas == null) return;
        if (!mFullCompositeDirty && mDirtyCompositeRect.isEmpty()) return;

        final Rect clipRect;
        if (mFullCompositeDirty) {
            clipRect = new Rect(0, 0, mCanvasWidth, mCanvasHeight);
        } else {
            clipRect = new Rect(mDirtyCompositeRect);
            if (!clipRect.intersect(0, 0, mCanvasWidth, mCanvasHeight)) {
                mDirtyCompositeRect.setEmpty();
                return;
            }
        }

        mCompositeCanvas.save();
        mCompositeCanvas.clipRect(clipRect);
        mCompositeCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.SRC);
        drawAllLayersToCanvas(mCompositeCanvas, clipRect);
        mCompositeCanvas.restore();

        mFullCompositeDirty = false;
        mDirtyCompositeRect.setEmpty();
    }

    public Bitmap copyBitmap(boolean withBackground) {
        if (mLayers.isEmpty() || mCanvasWidth <= 0 || mCanvasHeight <= 0) return null;
        commitStroke();
        syncCompositeBuffer();
        Bitmap result = Bitmap.createBitmap(mCanvasWidth, mCanvasHeight, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(result);
        if (withBackground && mPaperStyle.getArgb() != Color.TRANSPARENT) {
            c.drawColor(mPaperStyle.getArgb());
        }
        if (mCompositeBitmap != null && !mCompositeBitmap.isRecycled()) {
            c.drawBitmap(mCompositeBitmap, 0f, 0f, null);
        } else {
            drawAllLayersToCanvas(c, null);
        }
        return result;
    }

    private void drawAllLayersToCanvas(Canvas canvas, Rect clipBounds) {
        for (LayerEntry layer : mLayers) {
            if (!layer.visible || layer.tiledCanvas == null || layer.opacity <= 0.001f) continue;
            int alphaInt = Math.round(clamp(0f, 1f, layer.opacity) * 255f);
            if (layer.blendMode == LayerBlendMode.NORMAL) {
                mLayerBlendPaint.setXfermode(null);
                mLayerBlendPaint.setAlpha(alphaInt);
                layer.tiledCanvas.drawTo(canvas, 0, 0, mLayerBlendPaint, false, clipBounds);
            } else {
                mLayerBlendPaint.setXfermode(new PorterDuffXfermode(layer.blendMode.getPorterDuffMode()));
                mLayerBlendPaint.setAlpha(alphaInt);
                final int saveCount;
                if (clipBounds != null) {
                    saveCount = canvas.saveLayer(
                            clipBounds.left, clipBounds.top,
                            clipBounds.right, clipBounds.bottom,
                            mLayerBlendPaint);
                } else {
                    saveCount = canvas.saveLayer(0, 0, mCanvasWidth, mCanvasHeight, mLayerBlendPaint);
                }
                layer.tiledCanvas.drawTo(canvas, 0, 0, mLayerCopyPaint, false, clipBounds);
                canvas.restoreToCount(saveCount);
            }
        }
    }

    private int sampleCompositeColorAt(float screenX, float screenY) {
        if (mCanvasWidth <= 0 || mCanvasHeight <= 0) return mPenColor;
        float[] pt = new float[]{screenX - mPanX, screenY - mPanY};
        mZoomMatrixInv.mapPoints(pt);
        int docX = Math.round(pt[0]);
        int docY = Math.round(pt[1]);
        if (docX < 0 || docY < 0 || docX >= mCanvasWidth || docY >= mCanvasHeight) {
            return mPenColor;
        }
        syncCompositeBuffer();
        mSamplePixelBitmap.eraseColor(Color.TRANSPARENT);
        if (mPaperStyle.getArgb() != Color.TRANSPARENT) {
            mSamplePixelCanvas.drawColor(mPaperStyle.getArgb());
        } else {
            mSamplePixelCanvas.drawColor(Color.WHITE);
        }
        if (mCompositeBitmap != null && !mCompositeBitmap.isRecycled()) {
            mTmpSampleSrcRect.set(docX, docY, docX + 1, docY + 1);
            mSamplePixelCanvas.drawBitmap(mCompositeBitmap, mTmpSampleSrcRect, mTmpSampleDstRect, null);
        }
        return mSamplePixelBitmap.getPixel(0, 0);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        if (w <= 0 || h <= 0) return;
        if (mPendingWipRestore != null) {
            Runnable r = mPendingWipRestore;
            mPendingWipRestore = null;
            r.run();
            return;
        }
        if (mLayers.isEmpty()) {
            mCanvasWidth = DENSITY * w;
            mCanvasHeight = DENSITY * h;
            TiledBitmapCanvas base = createTiledCanvasForLayer(mCanvasWidth, mCanvasHeight, null);
            LayerEntry layer1 = new LayerEntry(UUID.randomUUID().toString(), "Layer 1", base);
            updateThumbnail(layer1);
            mLayers.add(layer1);
            mActiveLayerIndex = 0;
            invalidateCompositeFull();

            final Bitmap b = mPendingPaintBitmap;
            if (b != null) {
                mPendingPaintBitmap = null;
                paintBitmap(b, false);
            }
            fitToViewport();
            notifyStateChanged();
        } else {
            fitToViewport();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final long now = System.currentTimeMillis();

        if (!mLayers.isEmpty() && mCanvasWidth > 0 && mCanvasHeight > 0) {
            syncCompositeBuffer();

            final boolean transformed = mPanX != 0 || mPanY != 0
                    || !mZoomMatrix.isIdentity()
                    || mCanvasWidth != getWidth()
                    || mCanvasHeight != getHeight();

            if (transformed) {
                canvas.drawColor(mWorkspacePaint.getColor());
            }

            canvas.save();
            canvas.translate(mPanX, mPanY);
            canvas.concat(mZoomMatrix);

            if (transformed) {
                float shadowOffset = 8f / Math.max(0.2f, getZoomScale());
                canvas.drawRect(
                        shadowOffset, shadowOffset,
                        mCanvasWidth + shadowOffset, mCanvasHeight + shadowOffset,
                        mPaperShadowPaint);
            }

            if (mPaperStyle == PaperStyle.TRANSPARENT) {
                drawCheckerboard(canvas, mCanvasWidth, mCanvasHeight);
            } else {
                canvas.drawRect(0, 0, mCanvasWidth, mCanvasHeight, mPaperPaint);
            }

            if (mCompositeBitmap != null && !mCompositeBitmap.isRecycled()) {
                mBlitPaint.setFilterBitmap(getScale(mZoomMatrix) < 3f);
                canvas.drawBitmap(mCompositeBitmap, 0f, 0f, mBlitPaint);
            }
            drawGuidesAndSymmetry(canvas);
            canvas.restore();
        }

        if (mHovering && mHoverX >= 0 && mHoverY >= 0 && mToolMode != TOOL_PAN_ZOOM) {
            if (mToolMode == TOOL_FILL) {
                float dp = getResources().getDisplayMetrics().density;
                float r = Math.max(4f, 5f * dp);
                canvas.drawCircle(mHoverX, mHoverY, r, mHoverPaint);
                canvas.drawLine(mHoverX - r * 1.6f, mHoverY, mHoverX + r * 1.6f, mHoverY, mHoverPaint);
                canvas.drawLine(mHoverX, mHoverY - r * 1.6f, mHoverX, mHoverY + r * 1.6f, mHoverPaint);
            } else {
                float radiusPx = Math.max(3f, mRadiusMax * getZoomScale());
                canvas.drawCircle(mHoverX, mHoverY, radiusPx, mHoverPaint);
            }
        }

        if (mDebugFlags != 0) {
            final float dp = getContext().getResources().getDisplayMetrics().density;
            if ((mDebugFlags & FLAG_DEBUG_PRESSURE) != 0) {
                mPressureCooker.drawDebug(canvas, 24 * dp, canvas.getHeight() - 32 * dp);
            }
            if ((now - mLastFrameTime) > 0) {
                canvas.drawText(
                        String.format("%d fps", (int) (1000f / (now - mLastFrameTime))),
                        canvas.getWidth() - 96 * dp,
                        canvas.getHeight() - 32 * dp,
                        mDebugPaints[4]);
            }
        }
        mLastFrameTime = now;
    }

    private void drawCheckerboard(Canvas canvas, int w, int h) {
        final int step = 32;
        canvas.drawRect(0, 0, w, h, mCheckerLightPaint);
        for (int y = 0; y < h; y += step) {
            for (int x = ((y / step) % 2 == 0) ? 0 : step; x < w; x += step * 2) {
                canvas.drawRect(x, y, Math.min(w, x + step), Math.min(h, y + step), mCheckerDarkPaint);
            }
        }
    }

    private void ensureGuideGeometry() {
        if (mGuideMode == GUIDE_NONE || mCanvasWidth <= 0 || mCanvasHeight <= 0) return;
        if (mCachedGuideMode == mGuideMode
                && mCachedGuideWidth == mCanvasWidth
                && mCachedGuideHeight == mCanvasHeight) {
            return;
        }

        mCachedGuideMode = mGuideMode;
        mCachedGuideWidth = mCanvasWidth;
        mCachedGuideHeight = mCanvasHeight;
        mGuidePrimaryPath.reset();
        mGuideSecondaryPath.reset();
        mGuideDotPoints = null;

        final float dp = Math.max(1f, getResources().getDisplayMetrics().density);

        if (mGuideMode == GUIDE_DOT_GRID) {
            final int spacing = Math.max(36, Math.round(24f * dp));
            int cols = Math.max(0, (mCanvasWidth - 1) / spacing);
            int rows = Math.max(0, (mCanvasHeight - 1) / spacing);
            int count = cols * rows;
            if (count > 0) {
                float[] pts = new float[count * 2];
                int idx = 0;
                for (int r = 1; r <= rows; r++) {
                    float y = r * spacing;
                    for (int c = 1; c <= cols; c++) {
                        pts[idx++] = c * spacing;
                        pts[idx++] = y;
                    }
                }
                mGuideDotPoints = pts;
            }
        } else if (mGuideMode == GUIDE_SQUARE_GRID) {
            final int spacing = Math.max(44, Math.round(32f * dp));
            for (int x = spacing; x < mCanvasWidth; x += spacing) {
                mGuidePrimaryPath.moveTo(x, 0f);
                mGuidePrimaryPath.lineTo(x, mCanvasHeight);
            }
            for (int y = spacing; y < mCanvasHeight; y += spacing) {
                mGuidePrimaryPath.moveTo(0f, y);
                mGuidePrimaryPath.lineTo(mCanvasWidth, y);
            }
        } else if (mGuideMode == GUIDE_HEX_ISOMETRIC) {
            final float radius = clamp(48f, 140f, 34f * dp);
            final float dx = (float) (Math.sqrt(3.0) * radius);
            final float dy = 1.5f * radius;
            final float halfW = dx * 0.5f;
            final float halfR = radius * 0.5f;

            final int maxRow = (int) Math.ceil(mCanvasHeight / dy) + 1;
            final int maxCol = (int) Math.ceil(mCanvasWidth / dx) + 1;
            for (int row = -1; row <= maxRow; row++) {
                final float cy = row * dy;
                final float rowOffsetX = ((row & 1) == 0) ? 0f : halfW;
                for (int col = -1; col <= maxCol; col++) {
                    final float cx = col * dx + rowOffsetX;
                    final float v0x = cx;
                    final float v0y = cy - radius;
                    final float v1x = cx + halfW;
                    final float v1y = cy - halfR;
                    final float v2x = cx + halfW;
                    final float v2y = cy + halfR;
                    final float v3x = cx;
                    final float v3y = cy + radius;
                    final float v4x = cx - halfW;
                    final float v4y = cy + halfR;
                    final float v5x = cx - halfW;
                    final float v5y = cy - halfR;

                    // Draw 3 unique edges per hex so shared edges never overlap
                    mGuidePrimaryPath.moveTo(v0x, v0y);
                    mGuidePrimaryPath.lineTo(v1x, v1y);
                    mGuidePrimaryPath.lineTo(v2x, v2y);
                    mGuidePrimaryPath.lineTo(v3x, v3y);

                    // Isometric triangle inset lines (3 axes meeting at hex center)
                    mGuideSecondaryPath.moveTo(v0x, v0y);
                    mGuideSecondaryPath.lineTo(v3x, v3y);
                    mGuideSecondaryPath.moveTo(v1x, v1y);
                    mGuideSecondaryPath.lineTo(v4x, v4y);
                    mGuideSecondaryPath.moveTo(v2x, v2y);
                    mGuideSecondaryPath.lineTo(v5x, v5y);
                }
            }
        } else if (mGuideMode == GUIDE_THIRDS) {
            mGuidePrimaryPath.moveTo(mCanvasWidth / 3f, 0f);
            mGuidePrimaryPath.lineTo(mCanvasWidth / 3f, mCanvasHeight);
            mGuidePrimaryPath.moveTo(2f * mCanvasWidth / 3f, 0f);
            mGuidePrimaryPath.lineTo(2f * mCanvasWidth / 3f, mCanvasHeight);
            mGuidePrimaryPath.moveTo(0f, mCanvasHeight / 3f);
            mGuidePrimaryPath.lineTo(mCanvasWidth, mCanvasHeight / 3f);
            mGuidePrimaryPath.moveTo(0f, 2f * mCanvasHeight / 3f);
            mGuidePrimaryPath.lineTo(mCanvasWidth, 2f * mCanvasHeight / 3f);
        }
    }

    private void drawGuidesAndSymmetry(Canvas canvas) {
        if (mGuideMode != GUIDE_NONE) {
            ensureGuideGeometry();
            final float dp = Math.max(1f, getResources().getDisplayMetrics().density);
            final float invScale = 1f / Math.max(0.45f, getZoomScale());
            final int primaryColor = mPaperStyle.isDark() ? 0x8CE2E8F0 : 0x7A334155;
            final int secondaryColor = mPaperStyle.isDark() ? 0x54CBD5E1 : 0x4A475569;

            canvas.save();
            canvas.clipRect(0f, 0f, mCanvasWidth, mCanvasHeight);

            if (mGuideMode == GUIDE_DOT_GRID) {
                if (mGuideDotPoints != null && mGuideDotPoints.length >= 2) {
                    mGuidePaint.setColor(primaryColor);
                    mGuidePaint.setStyle(Paint.Style.STROKE);
                    mGuidePaint.setStrokeCap(Paint.Cap.ROUND);
                    mGuidePaint.setStrokeWidth(Math.max(3.5f, 2.3f * dp) * invScale);
                    canvas.drawPoints(mGuideDotPoints, mGuidePaint);
                }
            } else if (mGuideMode == GUIDE_HEX_ISOMETRIC) {
                mGuidePaint.setStyle(Paint.Style.STROKE);
                mGuidePaint.setStrokeCap(Paint.Cap.ROUND);
                mGuidePaint.setColor(secondaryColor);
                mGuidePaint.setStrokeWidth(Math.max(1.2f, 0.85f * dp) * invScale);
                canvas.drawPath(mGuideSecondaryPath, mGuidePaint);

                mGuidePaint.setColor(primaryColor);
                mGuidePaint.setStrokeWidth(Math.max(1.8f, 1.3f * dp) * invScale);
                canvas.drawPath(mGuidePrimaryPath, mGuidePaint);
            } else {
                mGuidePaint.setStyle(Paint.Style.STROKE);
                mGuidePaint.setStrokeCap(Paint.Cap.BUTT);
                mGuidePaint.setColor(primaryColor);
                float baseDp = (mGuideMode == GUIDE_THIRDS) ? 1.5f : 1.15f;
                mGuidePaint.setStrokeWidth(Math.max(1.6f, baseDp * dp) * invScale);
                canvas.drawPath(mGuidePrimaryPath, mGuidePaint);
            }

            canvas.restore();
        }

        if (mSymmetryMode != SYMMETRY_NONE) {
            final float dp = Math.max(1f, getResources().getDisplayMetrics().density);
            mSymmetryPaint.setStrokeWidth(Math.max(2f, 1.5f * dp) / Math.max(0.45f, getZoomScale()));
            if (mSymmetryMode == SYMMETRY_VERTICAL || mSymmetryMode == SYMMETRY_QUADRANT) {
                canvas.drawLine(mCanvasWidth * 0.5f, 0, mCanvasWidth * 0.5f, mCanvasHeight, mSymmetryPaint);
            }
            if (mSymmetryMode == SYMMETRY_HORIZONTAL || mSymmetryMode == SYMMETRY_QUADRANT) {
                canvas.drawLine(0, mCanvasHeight * 0.5f, mCanvasWidth, mCanvasHeight * 0.5f, mSymmetryPaint);
            }
        }
    }

    private static final float[] mvals = new float[9];

    public static float getScale(Matrix m) {
        m.getValues(mvals);
        return mvals[0];
    }

    static int getToolTypeCompat(MotionEvent me, int index) {
        return me.getToolType(index);
    }

    private void getCenter(MotionEvent event, float[] out) {
        int p = event.getPointerCount();
        out[0] = 0f;
        out[1] = 0f;
        for (int j = 0; j < p; j++) {
            out[0] += event.getX(j);
            out[1] += event.getY(j);
        }
        if (p > 0) {
            out[0] /= p;
            out[1] /= p;
        }
    }

    private double getSpan(MotionEvent event) {
        if (event.getPointerCount() < 2) return 0.0;
        return Math.hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1));
    }

    private void beginPinchPan(MotionEvent event) {
        mPinchInitialZoomMatrix.set(mZoomMatrix);
        getZoomPos(mPinchInitialPos);
        mPinchInitialSpan = getSpan(event);
        getCenter(event, mPinchTouchPoint);
        mPinchTouchPointDoc[0] = mPinchTouchPoint[0] - mPanX;
        mPinchTouchPointDoc[1] = mPinchTouchPoint[1] - mPanY;
        mZoomMatrixInv.mapPoints(mPinchTouchPointDoc);
    }

    private void updatePinchPan(MotionEvent event) {
        float[] newCenter = new float[2];
        getCenter(event, newCenter);
        float dx = newCenter[0] - mPinchTouchPoint[0];
        float dy = newCenter[1] - mPinchTouchPoint[1];
        double span = event.getPointerCount() >= 2 ? getSpan(event) : mPinchInitialSpan;
        double dSpan = Math.abs(span - mPinchInitialSpan);
        float dragThreshold = Math.max(12f, mTouchSlop * 0.9f);
        if (!mPinchDragging) {
            if (Math.hypot(dx, dy) <= dragThreshold && dSpan <= dragThreshold) {
                return;
            }
            mPinchDragging = true;
        }
        if (mPinchInitialSpan > 10.0 && event.getPointerCount() >= 2) {
            float scale = (float) (span / mPinchInitialSpan);
            if (scale > 0f) {
                Matrix m = new Matrix(mPinchInitialZoomMatrix);
                float currentScale = getScale(m);
                float targetScale = clamp(0.15f, 16.0f, scale * currentScale);
                if (Math.abs(targetScale - 1.0f) < 0.012f) {
                    targetScale = 1.0f;
                }
                float deltaScale = targetScale / currentScale;
                m.preScale(deltaScale, deltaScale, mPinchTouchPointDoc[0], mPinchTouchPointDoc[1]);
                setZoom(m);
            }
        }
        setZoomPos(mPinchInitialPos[0] + dx, mPinchInitialPos[1] + dy);
    }

    @Override
    public boolean onHoverEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_HOVER_ENTER || action == MotionEvent.ACTION_HOVER_MOVE) {
            mHoverX = event.getX();
            mHoverY = event.getY();
            mHovering = true;
            invalidate();
        } else if (action == MotionEvent.ACTION_HOVER_EXIT) {
            mHovering = false;
            invalidate();
        }
        return super.onHoverEvent(event);
    }

    private void clearPlotterSlots() {
        for (int i = 0; i < mSlotPointerIds.length; i++) {
            mSlotPointerIds[i] = -1;
        }
    }

    private MarkersPlotter findPlotterForPointer(int pointerId) {
        for (int i = 0; i < mSlotPointerIds.length; i++) {
            if (mSlotPointerIds[i] == pointerId) {
                return mStrokes[i];
            }
        }
        return null;
    }

    private MarkersPlotter allocatePlotterForPointer(int pointerId) {
        for (int i = 0; i < mSlotPointerIds.length; i++) {
            if (mSlotPointerIds[i] == pointerId) {
                return mStrokes[i];
            }
        }
        for (int i = 0; i < mSlotPointerIds.length; i++) {
            if (mSlotPointerIds[i] == -1) {
                mSlotPointerIds[i] = pointerId;
                mStrokes[i].discardFilter();
                return mStrokes[i];
            }
        }
        return null;
    }

    private void releasePlotterForPointer(int pointerId) {
        for (int i = 0; i < mSlotPointerIds.length; i++) {
            if (mSlotPointerIds[i] == pointerId) {
                mSlotPointerIds[i] = -1;
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        int nHistory = event.getHistorySize();
        int pointerCount = event.getPointerCount();
        long time = event.getEventTime();
        mButtons = event.getButtonState();
        mHovering = false;

        if (mZoomController != null && mZoomController.isZooming()) {
            return mZoomController.onZoomTouchEvent(event);
        } else if (mZoomMode) {
            return false;
        }

        // Eyedropper tool
        if (mToolMode == TOOL_EYEDROPPER) {
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
                int picked = sampleCompositeColorAt(event.getX(), event.getY());
                if (mSlateListener != null) mSlateListener.onColorSampled(picked, false);
            } else if (action == MotionEvent.ACTION_UP) {
                int picked = sampleCompositeColorAt(event.getX(), event.getY());
                if (mSlateListener != null) mSlateListener.onColorSampled(picked, true);
            }
            return true;
        }

        final int primaryTool = getToolTypeCompat(event, 0);

        if (mStylusOnlyMode) {
            boolean hasStylusPointer = false;
            for (int j = 0; j < pointerCount; j++) {
                int t = getToolTypeCompat(event, j);
                if (t == MotionEvent.TOOL_TYPE_STYLUS || t == MotionEvent.TOOL_TYPE_ERASER) {
                    hasStylusPointer = true;
                    break;
                }
            }
            if (!hasStylusPointer) {
                return true;
            }
        }

        // Guard against drawing on hidden or locked layer
        LayerEntry activeLayer = getActiveLayer();
        if (activeLayer == null || activeLayer.locked || !activeLayer.visible) {
            if (action == MotionEvent.ACTION_DOWN) {
                notifyMessage(activeLayer != null && activeLayer.locked
                        ? "Active layer is locked"
                        : "Active layer is hidden");
            }
            return true;
        }

        // Fill tool
        if (mToolMode == TOOL_FILL) {
            if (action == MotionEvent.ACTION_DOWN) {
                performFloodFillAt(event.getX(), event.getY());
            }
            return true;
        }

        // Stylus buttons / eraser tip handling
        if (action == MotionEvent.ACTION_DOWN) {
            mLastButtons = 0;
            mGestureStartTime = time;
            mPinchDragging = false;
            mMaxPointersInGesture = 1;
            clearPlotterSlots();
            commitStroke();
        }

        final int diffButtons = (mButtons ^ mLastButtons);
        boolean exitTempEraser = false;

        if (STYLUS_BUTTON3_ERASER && (diffButtons & MotionEvent.BUTTON_TERTIARY) != 0) {
            if ((mButtons & MotionEvent.BUTTON_TERTIARY) != 0) {
                mTemporaryEraserActive = true;
                applyActiveBrushToPlotters();
            } else {
                exitTempEraser = true;
            }
        }

        if (primaryTool == MotionEvent.TOOL_TYPE_ERASER && !mTemporaryEraserActive) {
            mTemporaryEraserActive = true;
            applyActiveBrushToPlotters();
        } else if (primaryTool != MotionEvent.TOOL_TYPE_ERASER
                && mTemporaryEraserActive
                && (mButtons & MotionEvent.BUTTON_TERTIARY) == 0) {
            exitTempEraser = true;
        }

        if (STYLUS_BUTTON2_HAND
                && MotionEvent.BUTTON_SECONDARY == (diffButtons & MotionEvent.BUTTON_SECONDARY)
                && (mButtons & MotionEvent.BUTTON_SECONDARY) != 0
                && mZoomController != null) {
            discardAllStrokes();
            clearPlotterSlots();
            TiledBitmapCanvas active = getActiveTiledCanvas();
            if (active != null) {
                active.discard();
                invalidateCompositeFull();
            }
            mZoomController.startTemporaryZoom(event);
            return true;
        }

        mLastButtons = mButtons;
        mEmpty = false;

        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            int j = event.getActionIndex();
            int pid = event.getPointerId(j);
            final int tool = getToolTypeCompat(event, j);
            if (!mStylusOnlyMode || tool == MotionEvent.TOOL_TYPE_STYLUS || tool == MotionEvent.TOOL_TYPE_ERASER) {
                MarkersPlotter plotter = allocatePlotterForPointer(pid);
                if (plotter != null) {
                    mTmpSpot.update(
                            event.getX(j),
                            event.getY(j),
                            event.getSize(j),
                            event.getPressure(j) + (tool == MotionEvent.TOOL_TYPE_STYLUS ? 0f : event.getSize(j)),
                            time,
                            tool
                    );
                    plotter.add(mTmpSpot);
                }
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
            int j = event.getActionIndex();
            int pid = event.getPointerId(j);
            MarkersPlotter plotter = findPlotterForPointer(pid);
            if (plotter != null) {
                final int tool = getToolTypeCompat(event, j);
                mTmpSpot.update(
                        event.getX(j),
                        event.getY(j),
                        event.getSize(j),
                        event.getPressure(j) + (tool == MotionEvent.TOOL_TYPE_STYLUS ? 0f : event.getSize(j)),
                        time,
                        tool
                );
                plotter.add(mTmpSpot);
                plotter.finish(time);
                releasePlotterForPointer(pid);
            }
        } else if (action == MotionEvent.ACTION_MOVE) {
            for (int i = 0; i < nHistory; i++) {
                for (int j = 0; j < pointerCount; j++) {
                    final int tool = getToolTypeCompat(event, j);
                    if (mStylusOnlyMode && tool != MotionEvent.TOOL_TYPE_STYLUS && tool != MotionEvent.TOOL_TYPE_ERASER) {
                        continue;
                    }
                    int pid = event.getPointerId(j);
                    MarkersPlotter plotter = findPlotterForPointer(pid);
                    if (plotter == null) {
                        plotter = allocatePlotterForPointer(pid);
                    }
                    if (plotter == null) continue;
                    mTmpSpot.update(
                            event.getHistoricalX(j, i),
                            event.getHistoricalY(j, i),
                            event.getHistoricalSize(j, i),
                            event.getHistoricalPressure(j, i)
                                    + (tool == MotionEvent.TOOL_TYPE_STYLUS ? 0f : event.getHistoricalSize(j, i)),
                            event.getHistoricalEventTime(i),
                            tool
                    );
                    plotter.add(mTmpSpot);
                }
            }
            for (int j = 0; j < pointerCount; j++) {
                final int tool = getToolTypeCompat(event, j);
                if (mStylusOnlyMode && tool != MotionEvent.TOOL_TYPE_STYLUS && tool != MotionEvent.TOOL_TYPE_ERASER) {
                    continue;
                }
                int pid = event.getPointerId(j);
                MarkersPlotter plotter = findPlotterForPointer(pid);
                if (plotter == null) {
                    plotter = allocatePlotterForPointer(pid);
                }
                if (plotter == null) continue;
                mTmpSpot.update(
                        event.getX(j),
                        event.getY(j),
                        event.getSize(j),
                        event.getPressure(j) + (tool == MotionEvent.TOOL_TYPE_STYLUS ? 0f : event.getSize(j)),
                        time,
                        tool
                );
                plotter.add(mTmpSpot);
            }
        }

        if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) {
            finishAllStrokes(time);
            clearPlotterSlots();
            commitStroke();
        }

        if (exitTempEraser) {
            mTemporaryEraserActive = false;
            applyActiveBrushToPlotters();
        }
        return true;
    }

    private void finishAllStrokes(long time) {
        for (MarkersPlotter stroke : mStrokes) {
            stroke.finish(time);
        }
    }

    private void discardAllStrokes() {
        for (MarkersPlotter stroke : mStrokes) {
            stroke.discardFilter();
        }
    }

    public static float lerp(float a, float b, float f) {
        return a + f * (b - a);
    }

    public static float clamp(float a, float b, float f) {
        return f < a ? a : (f > b ? b : f);
    }

    private void dirty(RectF r) {
        if (r == null || r.isEmpty()) return;
        invalidateCompositeRect(r);
        invalidate();
    }

    private void performFloodFillAt(float screenX, float screenY) {
        if (mCanvasWidth <= 0 || mCanvasHeight <= 0) return;
        LayerEntry active = getActiveLayer();
        if (active == null || active.tiledCanvas == null) return;
        if (active.locked || !active.visible) {
            notifyMessage(active.locked ? "Active layer is locked" : "Active layer is hidden");
            return;
        }

        float[] pt = new float[]{screenX - mPanX, screenY - mPanY};
        mZoomMatrixInv.mapPoints(pt);
        int docX = Math.round(pt[0]);
        int docY = Math.round(pt[1]);
        if (docX < 0 || docY < 0 || docX >= mCanvasWidth || docY >= mCanvasHeight) {
            return;
        }

        commitStroke();

        List<int[]> seeds = new ArrayList<>(4);
        seeds.add(new int[]{docX, docY});
        int mirrorX = mCanvasWidth - 1 - docX;
        int mirrorY = mCanvasHeight - 1 - docY;
        if (mSymmetryMode == SYMMETRY_VERTICAL || mSymmetryMode == SYMMETRY_QUADRANT) {
            seeds.add(new int[]{mirrorX, docY});
        }
        if (mSymmetryMode == SYMMETRY_HORIZONTAL || mSymmetryMode == SYMMETRY_QUADRANT) {
            seeds.add(new int[]{docX, mirrorY});
        }
        if (mSymmetryMode == SYMMETRY_QUADRANT) {
            seeds.add(new int[]{mirrorX, mirrorY});
        }

        int fillAlpha = Math.max(1, Math.min(255, Math.round(clamp(0.05f, 1.0f, mPenOpacity) * 255f)));
        int fillArgb = (mPenColor & 0x00FFFFFF) | (fillAlpha << 24);

        Bitmap layerBmp = null;
        FloodFiller.Result result = null;
        try {
            layerBmp = active.tiledCanvas.toBitmap();
            result = FloodFiller.fill(layerBmp, seeds, fillArgb, mFillTolerance, mFillFeather);
        } finally {
            if (layerBmp != null && !layerBmp.isRecycled()) {
                layerBmp.recycle();
            }
        }

        if (result == null || result.patchBitmap == null) {
            return;
        }

        try {
            Paint srcPaint = new Paint();
            srcPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC));
            srcPaint.setFilterBitmap(false);
            Rect srcRect = new Rect(0, 0, result.patchBitmap.getWidth(), result.patchBitmap.getHeight());
            RectF dstRect = new RectF(result.dirtyRect);
            active.tiledCanvas.drawBitmap(result.patchBitmap, srcRect, dstRect, srcPaint);
            active.tiledCanvas.commit();
            mEmpty = false;
            updateThumbnail(active);
            invalidateCompositeRect(dstRect);
            invalidate();
            notifyStateChanged();
        } finally {
            if (!result.patchBitmap.isRecycled()) {
                result.patchBitmap.recycle();
            }
        }
    }

    public void setZoomMode(boolean b) {
        mZoomMode = b;
    }

    public float getDrawingDensity() {
        return (float) DENSITY;
    }
}
