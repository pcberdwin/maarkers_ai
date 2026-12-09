package com.google.android.apps.markers;

import java.util.ArrayList;

import android.graphics.Bitmap;
import android.graphics.Bitmap.Config;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.Log;

public class TiledBitmapCanvas implements CanvasLite {
    public static final String TAG = "Markers/TBC";

    public static final boolean DEBUG_TILES_ON_COMMIT = false;
    private static final boolean DEBUG_VERBOSE = false;

    public static final int DEFAULT_TILE_SIZE = 256;
    private static final float INVALIDATE_PADDING = 4.0f;
    public static final int DEFAULT_NUM_VERSIONS = 12;

    private boolean mDebug = false;
    private int mTileSize = DEFAULT_TILE_SIZE;
    private int mMaxVersions = DEFAULT_NUM_VERSIONS;

    private class Tile {
        private class Version {
            int version;
            Canvas canvas;
            Bitmap bitmap;

            public Version(int version) {
                this.version = version;
                this.bitmap = Bitmap.createBitmap(mTileSize, mTileSize, mConfig);
                if (this.bitmap != null) {
                    this.canvas = new Canvas(this.bitmap);
                    this.canvas.translate(-x * mTileSize, -y * mTileSize);
                }
            }
        }

        int x, y;
        int top, bottom;
        int activeIndex = 0;
        boolean dirty;
        ArrayList<Version> versions;

        private String debugVersions() {
            StringBuilder sb = new StringBuilder();
            sb.append("bot=").append(bottom)
              .append(" top=").append(top)
              .append(" active=").append(activeIndex)
              .append(" [");
            for (int i = 0; i < versions.size(); i++) {
                if (i > 0) sb.append(" ");
                sb.append(versions.get(i).version);
            }
            sb.append("]");
            return sb.toString();
        }

        public Tile(int x, int y, int version) {
            this.x = x;
            this.y = y;
            this.versions = new ArrayList<>(mMaxVersions);
            this.bottom = version;
            this.top = -1;
            createVersion(version);
            if (top < 0) {
                throw new OutOfMemoryError("Could not create bitmap for tile " + x + "," + y);
            }
        }

        private Version createVersion(int version) {
            Version v;
            final int n = versions.size();
            if (n == mMaxVersions) {
                // Reuse the oldest version object & bitmap
                v = versions.remove(n - 1);
                v.version = version;
                if (!versions.isEmpty()) {
                    bottom = versions.get(versions.size() - 1).version;
                } else {
                    bottom = version;
                }
                v.bitmap.eraseColor(0);
            } else {
                v = new Version(version);
                if (v.bitmap == null) {
                    return null;
                }
            }
            if (!versions.isEmpty()) {
                v.canvas.drawBitmap(versions.get(0).bitmap, x * mTileSize, y * mTileSize, null);
            }
            versions.add(0, v);
            activeIndex = 0;
            top = version;
            if (mDebug && DEBUG_VERBOSE) {
                Log.v(TAG, String.format("createVersion %d: [%2d,%2d] %s", version, x, y, debugVersions()));
            }
            return v;
        }

        private void pruneAfter(int maxValidVersion) {
            boolean removedAny = false;
            while (!versions.isEmpty() && versions.get(0).version > maxValidVersion) {
                Version removed = versions.remove(0);
                if (removed.bitmap != null && !removed.bitmap.isRecycled()) {
                    removed.bitmap.recycle();
                }
                removedAny = true;
            }
            if (removedAny && !versions.isEmpty()) {
                top = versions.get(0).version;
                bottom = versions.get(versions.size() - 1).version;
            }
            activeIndex = 0;
        }

        private int findVersionIndex(int version) {
            for (int i = 0; i < versions.size(); i++) {
                if (versions.get(i).version <= version) {
                    return i;
                }
            }
            return versions.size() - 1;
        }

        private Version getVersion(int version) {
            if (activeIndex < versions.size() && versions.get(activeIndex).version == version) {
                return versions.get(activeIndex);
            }
            if (version > top) {
                return createVersion(version);
            }
            int idx = findVersionIndex(version);
            if (idx >= 0) {
                return versions.get(idx);
            }
            Log.e(TAG, "Tile.getVersion: don't have v" + version + " at " + x + "," + y);
            return null;
        }

        public void clear() {
            for (int i = 0; i < versions.size(); i++) {
                Bitmap bmp = versions.get(i).bitmap;
                if (bmp != null && !bmp.isRecycled()) {
                    bmp.recycle();
                }
            }
            versions.clear();
        }

        public Bitmap getBitmap() {
            if (versions.isEmpty()) return null;
            int idx = Math.max(0, Math.min(activeIndex, versions.size() - 1));
            return versions.get(idx).bitmap;
        }

        public Canvas getCanvas(int version) {
            Version v = getVersion(version);
            return v != null ? v.canvas : null;
        }

        public int getCurrentVersionNumber() {
            if (versions.isEmpty()) return 0;
            int idx = Math.max(0, Math.min(activeIndex, versions.size() - 1));
            return versions.get(idx).version;
        }

        public void moveToVersion(int toVersion) {
            int idx = findVersionIndex(toVersion);
            if (idx >= 0) {
                activeIndex = idx;
                dirty = true;
            }
        }
    }

    private Tile[] mTiles;

    private int mWidth, mHeight, mTilesX, mTilesY;
    private Config mConfig;

    private int mCurrentVersion = 0;
    private int mTopAvailableVersion = 0;
    private int mBottomVersion = 0;
    private int mNewVersion = 1;
    private boolean mVersionInUse = false;

    public TiledBitmapCanvas(Bitmap bitmap, int tileSize, int maxVersions) {
        mWidth = bitmap.getWidth();
        mHeight = bitmap.getHeight();
        mConfig = bitmap.getConfig() != null ? bitmap.getConfig() : Config.ARGB_8888;
        mTileSize = tileSize;
        mMaxVersions = Math.max(2, maxVersions);
        load(bitmap);
    }

    public TiledBitmapCanvas(Bitmap bitmap) {
        this(bitmap, DEFAULT_TILE_SIZE, DEFAULT_NUM_VERSIONS);
    }

    public TiledBitmapCanvas(int w, int h, Bitmap.Config config, int tileSize, int maxVersions) {
        mWidth = Math.max(1, w);
        mHeight = Math.max(1, h);
        mConfig = config;
        mTileSize = tileSize;
        mMaxVersions = Math.max(2, maxVersions);
        load(null);
    }

    public TiledBitmapCanvas(int w, int h, Bitmap.Config config) {
        this(w, h, config, DEFAULT_TILE_SIZE, DEFAULT_NUM_VERSIONS);
    }

    public void setDebug(boolean d) {
        mDebug = d;
    }

    public void recycleBitmaps() {
        if (mTiles == null) return;
        for (int i = 0; i < mTiles.length; i++) {
            if (mTiles[i] != null) {
                mTiles[i].clear();
                mTiles[i] = null;
            }
        }
        mTiles = null;
    }

    private void pruneRedoBranch() {
        if (mCurrentVersion >= mTopAvailableVersion) return;
        for (Tile t : mTiles) {
            if (t != null) {
                t.pruneAfter(mCurrentVersion);
            }
        }
        mTopAvailableVersion = mCurrentVersion;
        mNewVersion = mCurrentVersion + 1;
    }

    private Canvas getDrawingCanvas(Tile t) {
        if (!mVersionInUse) {
            if (mCurrentVersion < mTopAvailableVersion) {
                pruneRedoBranch();
            }
            mVersionInUse = true;
        }
        return t.getCanvas(mNewVersion);
    }

    private void load(Bitmap bitmap) {
        mTilesX = mWidth / mTileSize + ((mWidth % mTileSize) == 0 ? 0 : 1);
        mTilesY = mHeight / mTileSize + ((mHeight % mTileSize) == 0 ? 0 : 1);
        mTiles = new Tile[mTilesX * mTilesY];

        mCurrentVersion = 0;
        mTopAvailableVersion = 0;
        mBottomVersion = 0;
        mNewVersion = 1;
        mVersionInUse = false;

        final Paint paint = new Paint();
        for (int j = 0; j < mTilesY; j++) {
            for (int i = 0; i < mTilesX; i++) {
                final int p = j * mTilesX + i;
                final Tile t = new Tile(i, j, 0);
                mTiles[p] = t;
                if (bitmap != null) {
                    Canvas c = t.getCanvas(0);
                    if (c != null) {
                        c.drawBitmap(bitmap, 0, 0, paint);
                    }
                }
            }
        }
    }

    public static int max(int a, int b) {
        return (b > a) ? b : a;
    }

    public static int min(int a, int b) {
        return (b < a) ? b : a;
    }

    public void drawRect(float l, float t, float r, float b, Paint paint) {
        if (mTiles == null) return;
        final int tilel = max(0, (int) Math.floor((l - INVALIDATE_PADDING) / mTileSize));
        final int tilet = max(0, (int) Math.floor((t - INVALIDATE_PADDING) / mTileSize));
        final int tiler = min(mTilesX - 1, (int) Math.floor((r + INVALIDATE_PADDING) / mTileSize));
        final int tileb = min(mTilesY - 1, (int) Math.floor((b + INVALIDATE_PADDING) / mTileSize));
        for (int tiley = tilet; tiley <= tileb; tiley++) {
            for (int tilex = tilel; tilex <= tiler; tilex++) {
                final Tile tile = mTiles[tiley * mTilesX + tilex];
                Canvas c = getDrawingCanvas(tile);
                if (c != null) {
                    c.drawRect(l, t, r, b, paint);
                    tile.dirty = true;
                }
            }
        }
    }

    public void drawCircle(float x, float y, float r, Paint paint) {
        if (mTiles == null) return;
        final float invalR = r + INVALIDATE_PADDING;
        final int tilel = max(0, (int) Math.floor((x - invalR) / mTileSize));
        final int tilet = max(0, (int) Math.floor((y - invalR) / mTileSize));
        final int tiler = min(mTilesX - 1, (int) Math.floor((x + invalR) / mTileSize));
        final int tileb = min(mTilesY - 1, (int) Math.floor((y + invalR) / mTileSize));
        for (int tiley = tilet; tiley <= tileb; tiley++) {
            for (int tilex = tilel; tilex <= tiler; tilex++) {
                final Tile tile = mTiles[tiley * mTilesX + tilex];
                Canvas c = getDrawingCanvas(tile);
                if (c != null) {
                    c.drawCircle(x, y, r, paint);
                    tile.dirty = true;
                }
            }
        }
    }

    public void drawColor(int color, PorterDuff.Mode mode) {
        if (mTiles == null) return;
        for (int i = 0; i < mTiles.length; i++) {
            final Tile tile = mTiles[i];
            Canvas c = getDrawingCanvas(tile);
            if (c != null) {
                c.drawColor(color, mode);
                tile.dirty = true;
            }
        }
    }

    public void drawPath(Path path, RectF bounds, Paint paint) {
        if (mTiles == null || path == null || bounds == null) return;
        final int tilel = max(0, (int) Math.floor((bounds.left - INVALIDATE_PADDING) / mTileSize));
        final int tilet = max(0, (int) Math.floor((bounds.top - INVALIDATE_PADDING) / mTileSize));
        final int tiler = min(mTilesX - 1, (int) Math.floor((bounds.right + INVALIDATE_PADDING) / mTileSize));
        final int tileb = min(mTilesY - 1, (int) Math.floor((bounds.bottom + INVALIDATE_PADDING) / mTileSize));
        for (int tiley = tilet; tiley <= tileb; tiley++) {
            for (int tilex = tilel; tilex <= tiler; tilex++) {
                final Tile tile = mTiles[tiley * mTilesX + tilex];
                Canvas c = getDrawingCanvas(tile);
                if (c != null) {
                    c.drawPath(path, paint);
                    tile.dirty = true;
                }
            }
        }
    }

    @Override
    public void drawBitmap(Bitmap bitmap, Rect src, RectF dst, Paint paint) {
        if (mTiles == null) return;
        final int tilel = max(0, (int) Math.floor((dst.left - INVALIDATE_PADDING) / mTileSize));
        final int tilet = max(0, (int) Math.floor((dst.top - INVALIDATE_PADDING) / mTileSize));
        final int tiler = min(mTilesX - 1, (int) Math.floor((dst.right + INVALIDATE_PADDING) / mTileSize));
        final int tileb = min(mTilesY - 1, (int) Math.floor((dst.bottom + INVALIDATE_PADDING) / mTileSize));
        for (int tiley = tilet; tiley <= tileb; tiley++) {
            for (int tilex = tilel; tilex <= tiler; tilex++) {
                final Tile tile = mTiles[tiley * mTilesX + tilex];
                Canvas c = getDrawingCanvas(tile);
                if (c != null) {
                    c.drawBitmap(bitmap, src, dst, paint);
                    tile.dirty = true;
                }
            }
        }
    }

    @Override
    public void drawBitmap(Bitmap bitmap, Matrix matrix, Paint paint) {
        if (mTiles == null) return;
        RectF dst = new RectF(0, 0, bitmap.getWidth(), bitmap.getHeight());
        matrix.mapRect(dst);
        final int tilel = max(0, (int) Math.floor((dst.left - INVALIDATE_PADDING) / mTileSize));
        final int tilet = max(0, (int) Math.floor((dst.top - INVALIDATE_PADDING) / mTileSize));
        final int tiler = min(mTilesX - 1, (int) Math.floor((dst.right + INVALIDATE_PADDING) / mTileSize));
        final int tileb = min(mTilesY - 1, (int) Math.floor((dst.bottom + INVALIDATE_PADDING) / mTileSize));
        for (int tiley = tilet; tiley <= tileb; tiley++) {
            for (int tilex = tilel; tilex <= tiler; tilex++) {
                final Tile tile = mTiles[tiley * mTilesX + tilex];
                Canvas c = getDrawingCanvas(tile);
                if (c != null) {
                    c.drawBitmap(bitmap, matrix, paint);
                    tile.dirty = true;
                }
            }
        }
    }

    private static final Paint dbgPaint = new Paint(0);
    private static final Paint dbgStroke = new Paint(0);
    private static final Paint dbgTextPaint = new Paint(0);

    static {
        dbgStroke.setColor(0x80000000);
        dbgStroke.setStrokeWidth(3.0f);
        dbgStroke.setStyle(Paint.Style.STROKE);
        dbgTextPaint.setColor(0x80000000);
        dbgTextPaint.setTextSize(20.0f);
    }

    static final int[] DEBUG_COLORS = {
        0x40FF0000, 0x40FFFF00, 0x4000FF00, 0x400000FF, 0x40FF00FF,
        0x40AA0000, 0x40AAAA00, 0x4000AA00, 0x400000AA, 0x40AA00AA,
        0x40770000, 0x40777700, 0x40007700, 0x40000077, 0x40770077,
    };

    @Override
    public void drawTo(Canvas drawCanvas, float left, float top, Paint paint, boolean onlyDirty) {
        drawTo(drawCanvas, left, top, paint, onlyDirty, null);
    }

    public void drawTo(Canvas drawCanvas, float left, float top, Paint paint, boolean onlyDirty, Rect clipDocRect) {
        if (mTiles == null) return;
        final Rect src = new Rect(0, 0, mTileSize, mTileSize);
        final Rect dst = new Rect(0, 0, mTileSize, mTileSize);
        drawCanvas.save();
        drawCanvas.translate(-left, -top);
        drawCanvas.clipRect(0, 0, mWidth, mHeight);
        final int minTileX = clipDocRect != null ? max(0, clipDocRect.left / mTileSize) : 0;
        final int minTileY = clipDocRect != null ? max(0, clipDocRect.top / mTileSize) : 0;
        final int maxTileX = clipDocRect != null ? min(mTilesX - 1, clipDocRect.right / mTileSize) : (mTilesX - 1);
        final int maxTileY = clipDocRect != null ? min(mTilesY - 1, clipDocRect.bottom / mTileSize) : (mTilesY - 1);
        for (int j = minTileY; j <= maxTileY; j++) {
            for (int i = minTileX; i <= maxTileX; i++) {
                dst.offsetTo(i * mTileSize, j * mTileSize);
                final int p = j * mTilesX + i;
                final Tile tile = mTiles[p];
                if (!onlyDirty || tile.dirty) {
                    Bitmap tileBmp = tile.getBitmap();
                    if (tileBmp != null && !tileBmp.isRecycled()) {
                        drawCanvas.drawBitmap(tileBmp, src, dst, paint);
                    }
                    tile.dirty = false;
                    if (mDebug) {
                        int ver = tile.getCurrentVersionNumber();
                        dbgPaint.setColor(DEBUG_COLORS[ver % DEBUG_COLORS.length]);
                        drawCanvas.drawRect(dst, dbgPaint);
                        drawCanvas.drawText(
                                String.format("%d,%d v%d", tile.x, tile.y, ver),
                                dst.left + 4, dst.bottom - 4, dbgTextPaint);
                    }
                }
            }
        }
        drawCanvas.restore();
    }

    public int getWidth() {
        return mWidth;
    }

    public int getHeight() {
        return mHeight;
    }

    public Bitmap toBitmap() {
        return toBitmap(0);
    }

    public Bitmap toBitmap(int bgcolor) {
        Bitmap bitmap = Bitmap.createBitmap(mWidth, mHeight, mConfig);
        Canvas canvas = new Canvas(bitmap);

        if (bgcolor != Color.TRANSPARENT) {
            canvas.drawColor(bgcolor);
        }

        drawTo(canvas, 0, 0, null, false);
        return bitmap;
    }

    public void commit() {
        if (!mVersionInUse) return;

        mCurrentVersion = mNewVersion;
        mTopAvailableVersion = mCurrentVersion;
        mNewVersion = mCurrentVersion + 1;
        if (mCurrentVersion - mBottomVersion >= mMaxVersions) {
            mBottomVersion = mCurrentVersion - mMaxVersions + 1;
        }
        mVersionInUse = false;
        if (mDebug && DEBUG_TILES_ON_COMMIT) {
            Log.v(TAG, "commit: cur=" + mCurrentVersion + " top=" + mTopAvailableVersion + " bot=" + mBottomVersion);
        }
    }

    public void discard() {
        if (mVersionInUse) {
            for (Tile t : mTiles) {
                if (t != null) {
                    t.pruneAfter(mCurrentVersion);
                    t.dirty = true;
                }
            }
            mVersionInUse = false;
            mNewVersion = mCurrentVersion + 1;
        }
    }

    public boolean canUndo() {
        return mCurrentVersion > mBottomVersion || mVersionInUse;
    }

    public boolean canRedo() {
        return !mVersionInUse && mCurrentVersion < mTopAvailableVersion;
    }

    public boolean step(int delta) {
        if (mTiles == null) return false;
        if (mVersionInUse) {
            commit();
        }
        int target = mCurrentVersion + delta;
        if (target < mBottomVersion) target = mBottomVersion;
        if (target > mTopAvailableVersion) target = mTopAvailableVersion;
        if (target == mCurrentVersion) return false;

        if (mDebug) {
            Log.v(TAG, String.format("step(%d): cur=%d target=%d top=%d bot=%d",
                    delta, mCurrentVersion, target, mTopAvailableVersion, mBottomVersion));
        }
        for (int i = 0; i < mTiles.length; i++) {
            final Tile tile = mTiles[i];
            if (tile != null) {
                tile.moveToVersion(target);
            }
        }
        mCurrentVersion = target;
        mNewVersion = mCurrentVersion + 1;
        return true;
    }
}
