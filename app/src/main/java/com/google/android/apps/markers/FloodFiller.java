package com.google.android.apps.markers;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;

import java.util.Arrays;
import java.util.List;

/**
 * Scanline flood fill with subpixel-aware anti-aliased edge under-painting and feathering.
 *
 * For transparent/translucent regions bounded by anti-aliased strokes, the fill is composited
 * BEHIND (DST_OVER) semi-transparent boundary pixels so the original stroke anti-aliasing defines
 * the transition with zero haloing or stair-stepping. For opaque boundaries, distance-weighted
 * coverage and a boundary smoothing pass anti-alias the transition cleanly.
 */
public final class FloodFiller {

    private FloodFiller() {}

    public static final class Result {
        public final Bitmap patchBitmap;
        public final Rect dirtyRect;

        public Result(Bitmap patchBitmap, Rect dirtyRect) {
            this.patchBitmap = patchBitmap;
            this.dirtyRect = dirtyRect;
        }
    }

    public static Result fill(
            Bitmap layerBitmap,
            List<int[]> seedPoints,
            int fillArgb,
            float toleranceNorm,
            float featherNorm
    ) {
        if (layerBitmap == null || layerBitmap.isRecycled() || seedPoints == null || seedPoints.isEmpty()) {
            return null;
        }

        final int w = layerBitmap.getWidth();
        final int h = layerBitmap.getHeight();
        if (w <= 0 || h <= 0) return null;

        final int total = w * h;
        final int[] pixels = new int[total];
        layerBitmap.getPixels(pixels, 0, w, 0, 0, w, h);

        final int tol = Math.max(8, Math.min(235, Math.round(toleranceNorm * 255f)));
        final float feather = Math.max(0f, Math.min(1f, featherNorm));

        final int fillA = (fillArgb >>> 24) & 0xFF;
        final int fillR = (fillArgb >>> 16) & 0xFF;
        final int fillG = (fillArgb >>> 8) & 0xFF;
        final int fillB = fillArgb & 0xFF;

        if (fillA == 0) {
            return null;
        }

        // Coverage values 0..255 (stored in short/int via unsigned byte & 0xFF)
        final byte[] cov = new byte[total];
        // State tags: 0 = unvisited, 1 = core, 2 = fringe ring 1, 3 = fringe ring 2
        final byte[] tag = new byte[total];
        // Track whether each pixel came from a translucent-background seed (prefers DST_OVER on border)
        final byte[] translucentSeedFlag = new byte[total];

        final int[] spanStack = new int[Math.min(total, 16384)];
        int[] stack = spanStack;

        int minX = w, minY = h, maxX = -1, maxY = -1;
        boolean anyCore = false;

        // Snapshot seed colors before any mutation (all pixels are unmodified during mask phase)
        for (int s = 0; s < seedPoints.size(); s++) {
            final int[] pt = seedPoints.get(s);
            if (pt == null || pt.length < 2) continue;
            final int sx = pt[0];
            final int sy = pt[1];
            if (sx < 0 || sy < 0 || sx >= w || sy >= h) continue;

            final int seedIdx = sy * w + sx;
            if (tag[seedIdx] == 1) continue;

            final int seedArgb = pixels[seedIdx];
            if (seedArgb == fillArgb && fillA == 255) continue;

            final int sa = (seedArgb >>> 24) & 0xFF;
            final int sr = ((seedArgb >>> 16) & 0xFF) * sa;
            final int sg = ((seedArgb >>> 8) & 0xFF) * sa;
            final int sb = (seedArgb & 0xFF) * sa;
            final int psr = (sr + 127) / 255;
            final int psg = (sg + 127) / 255;
            final int psb = (sb + 127) / 255;
            final byte seedKind = (sa <= 20) ? (byte) 1 : (byte) 0;

            int sp = 0;
            stack[sp++] = seedIdx;

            while (sp > 0) {
                final int idx = stack[--sp];
                if (tag[idx] == 1) continue;

                final int y = idx / w;
                int x = idx - y * w;

                if (premulDist(pixels[idx], sa, psr, psg, psb) > tol) continue;

                // Walk left
                int lx = x;
                while (lx > 0) {
                    final int leftIdx = y * w + (lx - 1);
                    if (tag[leftIdx] == 1) break;
                    if (premulDist(pixels[leftIdx], sa, psr, psg, psb) > tol) break;
                    lx--;
                }

                // Walk right
                int rx = x;
                while (rx < w - 1) {
                    final int rightIdx = y * w + (rx + 1);
                    if (tag[rightIdx] == 1) break;
                    if (premulDist(pixels[rightIdx], sa, psr, psg, psb) > tol) break;
                    rx++;
                }

                // Mark scanline span
                final int rowOffset = y * w;
                for (int px = lx; px <= rx; px++) {
                    final int pIdx = rowOffset + px;
                    tag[pIdx] = 1;
                    cov[pIdx] = (byte) 255;
                    translucentSeedFlag[pIdx] = seedKind;
                }

                anyCore = true;
                if (lx < minX) minX = lx;
                if (rx > maxX) maxX = rx;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;

                // Scan above & below (ensure capacity up front for worst-case checkerboard row)
                final int maxNewSpans = ((rx - lx) >> 1) + 4;
                if (sp + maxNewSpans * 2 >= stack.length) {
                    stack = Arrays.copyOf(stack, Math.max(stack.length * 2, sp + maxNewSpans * 2 + 16));
                }
                if (y > 0) {
                    sp = pushSpansOnRow(pixels, tag, w, y - 1, lx, rx, sa, psr, psg, psb, tol, stack, sp);
                }
                if (y < h - 1) {
                    sp = pushSpansOnRow(pixels, tag, w, y + 1, lx, rx, sa, psr, psg, psb, tol, stack, sp);
                }
            }
        }

        if (!anyCore || maxX < minX || maxY < minY) {
            return null;
        }

        // Expand dirty bbox slightly to collect AA / feather boundary cleanly
        final int pad = 3;
        final int bMinX = Math.max(0, minX - pad);
        final int bMinY = Math.max(0, minY - pad);
        final int bMaxX = Math.min(w - 1, maxX + pad);
        final int bMaxY = Math.min(h - 1, maxY + pad);

        // Stage 2: Collect Ring 1 (immediate boundary adjacent to Core)
        final int aaSpan = Math.round(36f + feather * 124f); // range ~36..160
        final int ring1AlphaCap = 251;

        final int[] ringQueue = new int[Math.max(256, ((bMaxX - bMinX + 1) + (bMaxY - bMinY + 1)) * 4)];
        int[] r1List = ringQueue;
        int r1Count = 0;

        for (int y = bMinY; y <= bMaxY; y++) {
            final int rowOffset = y * w;
            for (int x = bMinX; x <= bMaxX; x++) {
                final int idx = rowOffset + x;
                if (tag[idx] != 0) continue;

                // Check 4-connected neighbors first, then diagonal if feather > 0.15
                int coreNeighbors = 0;
                int coreSampleIdx = -1;

                if (x > 0 && tag[idx - 1] == 1) { coreNeighbors++; coreSampleIdx = idx - 1; }
                if (x < w - 1 && tag[idx + 1] == 1) { coreNeighbors++; coreSampleIdx = idx + 1; }
                if (y > 0 && tag[idx - w] == 1) { coreNeighbors++; coreSampleIdx = idx - w; }
                if (y < h - 1 && tag[idx + w] == 1) { coreNeighbors++; coreSampleIdx = idx + w; }

                boolean diagOnly = false;
                if (coreNeighbors == 0 && feather > 0.15f) {
                    if (x > 0 && y > 0 && tag[idx - w - 1] == 1) { coreNeighbors++; coreSampleIdx = idx - w - 1; diagOnly = true; }
                    if (x < w - 1 && y > 0 && tag[idx - w + 1] == 1) { coreNeighbors++; coreSampleIdx = idx - w + 1; diagOnly = true; }
                    if (x > 0 && y < h - 1 && tag[idx + w - 1] == 1) { coreNeighbors++; coreSampleIdx = idx + w - 1; diagOnly = true; }
                    if (x < w - 1 && y < h - 1 && tag[idx + w + 1] == 1) { coreNeighbors++; coreSampleIdx = idx + w + 1; diagOnly = true; }
                }

                if (coreNeighbors == 0 || coreSampleIdx < 0) continue;

                final int pxArgb = pixels[idx];
                final int origA = (pxArgb >>> 24) & 0xFF;
                final byte seedKind = translucentSeedFlag[coreSampleIdx];
                translucentSeedFlag[idx] = seedKind;

                int cVal = 0;
                if (seedKind == 1 && origA <= ring1AlphaCap) {
                    // Transparent seed -> pen stroke AA fringe: under-paint behind stroke
                    float base = diagOnly ? (0.72f + 0.28f * feather) : (0.82f + 0.18f * feather);
                    if (origA > tol + aaSpan) {
                        float t = 1f - Math.min(1f, (origA - (tol + aaSpan)) / 96f);
                        base *= (0.45f + 0.55f * t);
                    }
                    cVal = Math.max(0, Math.min(255, Math.round(255f * base)));
                } else {
                    // Opaque boundary pixel: compute distance-weighted + neighbor-smoothed AA coverage
                    final int refArgb = pixels[coreSampleIdx];
                    final int ra = (refArgb >>> 24) & 0xFF;
                    final int rr = ((refArgb >>> 16) & 0xFF) * ra / 255;
                    final int rg = ((refArgb >>> 8) & 0xFF) * ra / 255;
                    final int rb = (refArgb & 0xFF) * ra / 255;
                    final int d = premulDist(pxArgb, ra, rr, rg, rb);

                    float distFactor = Math.max(0f, Math.min(1f, 1f - (d / (float) Math.max(24, tol + aaSpan))));
                    float cornerFactor = Math.min(1f, (coreNeighbors + (diagOnly ? 0.2f : 0.7f)) / 3.2f);
                    float combined = Math.max(distFactor, cornerFactor * feather * 0.75f);
                    if (diagOnly) combined *= 0.65f;
                    cVal = Math.max(0, Math.min(255, Math.round(255f * combined)));
                }

                if (cVal > 0) {
                    tag[idx] = 2;
                    cov[idx] = (byte) cVal;
                    if (r1Count >= r1List.length) {
                        r1List = Arrays.copyOf(r1List, r1List.length * 2);
                    }
                    r1List[r1Count++] = idx;
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }

        // Stage 3: Ring 2 (subtle outer AA feather when feather >= 0.35, strictly into border pixels)
        if (feather >= 0.35f && r1Count > 0) {
            final float ring2Strength = (feather - 0.35f) / 0.65f; // 0..1
            for (int i = 0; i < r1Count; i++) {
                final int parentIdx = r1List[i];
                final int pxArgb = pixels[parentIdx];
                final int parentAlpha = (pxArgb >>> 24) & 0xFF;
                final byte seedKind = translucentSeedFlag[parentIdx];

                // Never step past solid high-opacity stroke cores
                if (seedKind == 1 && parentAlpha >= 220) continue;

                final int py = parentIdx / w;
                final int px = parentIdx - py * w;
                final int parentCov = cov[parentIdx] & 0xFF;
                if (parentCov < 48) continue;

                for (int dir = 0; dir < 4; dir++) {
                    final int nx = (dir == 0) ? px - 1 : (dir == 1) ? px + 1 : px;
                    final int ny = (dir == 2) ? py - 1 : (dir == 3) ? py + 1 : py;
                    if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
                    final int nIdx = ny * w + nx;
                    if (tag[nIdx] != 0) continue;

                    final int nArgb = pixels[nIdx];
                    final int nAlpha = (nArgb >>> 24) & 0xFF;
                    if (seedKind == 1 && nAlpha <= tol) {
                        // Do not cross back into empty region on far side of thin line
                        continue;
                    }
                    if (seedKind == 1 && nAlpha < 252) {
                        int c2 = Math.round(parentCov * ring2Strength * 0.58f);
                        if (c2 > (cov[nIdx] & 0xFF)) {
                            tag[nIdx] = 3;
                            cov[nIdx] = (byte) Math.min(255, c2);
                            translucentSeedFlag[nIdx] = seedKind;
                            if (nx < minX) minX = nx;
                            if (nx > maxX) maxX = nx;
                            if (ny < minY) minY = ny;
                            if (ny > maxY) maxY = ny;
                        }
                    } else if (seedKind == 0) {
                        int c2 = Math.round(parentCov * ring2Strength * 0.40f);
                        if (c2 > 8 && c2 > (cov[nIdx] & 0xFF)) {
                            tag[nIdx] = 3;
                            cov[nIdx] = (byte) Math.min(255, c2);
                            translucentSeedFlag[nIdx] = seedKind;
                            if (nx < minX) minX = nx;
                            if (nx > maxX) maxX = nx;
                            if (ny < minY) minY = ny;
                            if (ny > maxY) maxY = ny;
                        }
                    }
                }
            }
        }

        // Stage 4: Gentle 3x3 smoothing on opaque boundary pixels only (eliminates 1px staircases)
        if (feather > 0.25f) {
            final int sMinX = Math.max(1, minX);
            final int sMinY = Math.max(1, minY);
            final int sMaxX = Math.min(w - 2, maxX);
            final int sMaxY = Math.min(h - 2, maxY);
            final byte[] smoothedCov = Arrays.copyOf(cov, cov.length);
            for (int y = sMinY; y <= sMaxY; y++) {
                final int row = y * w;
                for (int x = sMinX; x <= sMaxX; x++) {
                    final int idx = row + x;
                    if (tag[idx] < 2) continue;
                    if (translucentSeedFlag[idx] != 0) continue; // stroke AA already optimal via DST_OVER
                    int sum = (cov[idx] & 0xFF) * 4
                            + ((cov[idx - 1] & 0xFF) + (cov[idx + 1] & 0xFF)
                            + (cov[idx - w] & 0xFF) + (cov[idx + w] & 0xFF)) * 2
                            + (cov[idx - w - 1] & 0xFF) + (cov[idx - w + 1] & 0xFF)
                            + (cov[idx + w - 1] & 0xFF) + (cov[idx + w + 1] & 0xFF);
                    int avg = (sum + 8) >> 4;
                    smoothedCov[idx] = (byte) Math.round(
                            (cov[idx] & 0xFF) * (1f - feather * 0.6f) + avg * (feather * 0.6f)
                    );
                }
            }
            System.arraycopy(smoothedCov, 0, cov, 0, cov.length);
        }

        // Stage 5: Apply composited fill ONLY within dirty bounding box
        final int patchW = maxX - minX + 1;
        final int patchH = maxY - minY + 1;
        final int[] patchPixels = new int[patchW * patchH];

        for (int py = 0; py < patchH; py++) {
            final int y = minY + py;
            final int srcRow = y * w + minX;
            final int dstRow = py * patchW;
            for (int px = 0; px < patchW; px++) {
                final int sIdx = srcRow + px;
                final int orig = pixels[sIdx];
                final int c = cov[sIdx] & 0xFF;
                if (c == 0) {
                    patchPixels[dstRow + px] = orig;
                    continue;
                }

                final int effAlpha = (fillA * c + 127) / 255;
                if (effAlpha <= 0) {
                    patchPixels[dstRow + px] = orig;
                    continue;
                }

                final int origA = (orig >>> 24) & 0xFF;
                final byte kind = tag[sIdx];

                if (origA == 0) {
                    patchPixels[dstRow + px] = (effAlpha << 24) | (fillR << 16) | (fillG << 8) | fillB;
                } else if (kind >= 2 && origA < 255) {
                    // Boundary AA fringe of a pen stroke -> blend fill BEHIND stroke!
                    patchPixels[dstRow + px] = blendDstOver(orig, effAlpha, fillR, fillG, fillB);
                } else if (kind == 1 && translucentSeedFlag[sIdx] == 1) {
                    // Very faint outer stroke fringe inside core -> blend fill BEHIND stroke!
                    patchPixels[dstRow + px] = blendDstOver(orig, effAlpha, fillR, fillG, fillB);
                } else {
                    // Interior or opaque boundary -> blend fill OVER
                    patchPixels[dstRow + px] = blendSrcOver(orig, effAlpha, fillR, fillG, fillB);
                }
            }
        }

        Bitmap patchBitmap = Bitmap.createBitmap(patchPixels, patchW, patchH, Bitmap.Config.ARGB_8888);
        Rect dirtyRect = new Rect(minX, minY, maxX + 1, maxY + 1);
        return new Result(patchBitmap, dirtyRect);
    }

    private static int pushSpansOnRow(
            int[] pixels, byte[] tag, int w, int rowY, int lx, int rx,
            int sa, int psr, int psg, int psb, int tol,
            int[] stack, int sp
    ) {
        final int rowOffset = rowY * w;
        boolean inSpan = false;
        for (int px = lx; px <= rx; px++) {
            final int pIdx = rowOffset + px;
            final boolean match = (tag[pIdx] == 0) && (premulDist(pixels[pIdx], sa, psr, psg, psb) <= tol);
            if (match) {
                if (!inSpan) {
                    if (sp >= stack.length) {
                        return -sp - 1;
                    }
                    stack[sp++] = pIdx;
                    inSpan = true;
                }
            } else {
                inSpan = false;
            }
        }
        return sp;
    }

    private static int premulDist(int argb, int sa, int psr, int psg, int psb) {
        final int a = (argb >>> 24) & 0xFF;
        if (a == 0 && sa == 0) return 0;
        final int r = (((argb >>> 16) & 0xFF) * a + 127) / 255;
        final int g = (((argb >>> 8) & 0xFF) * a + 127) / 255;
        final int b = ((argb & 0xFF) * a + 127) / 255;
        final int da = Math.abs(a - sa);
        final int dr = Math.abs(r - psr);
        final int dg = Math.abs(g - psg);
        final int db = Math.abs(b - psb);
        return Math.max(Math.max(da, dr), Math.max(dg, db));
    }

    private static int blendDstOver(int dst, int srcA, int srcR, int srcG, int srcB) {
        final int dstA = (dst >>> 24) & 0xFF;
        if (dstA == 0) {
            return (srcA << 24) | (srcR << 16) | (srcG << 8) | srcB;
        }
        if (dstA == 255 || srcA == 0) {
            return dst;
        }
        final int dstR = (dst >>> 16) & 0xFF;
        final int dstG = (dst >>> 8) & 0xFF;
        final int dstB = dst & 0xFF;
        final int invDstA = 255 - dstA;
        final int outA255 = dstA * 255 + srcA * invDstA;
        if (outA255 <= 0) return Color.TRANSPARENT;
        final int outA = Math.min(255, (outA255 + 127) / 255);
        final int half = outA255 >> 1;
        final int outR = Math.min(255, (dstR * dstA * 255 + srcR * srcA * invDstA + half) / outA255);
        final int outG = Math.min(255, (dstG * dstA * 255 + srcG * srcA * invDstA + half) / outA255);
        final int outB = Math.min(255, (dstB * dstA * 255 + srcB * srcA * invDstA + half) / outA255);
        return (outA << 24) | (outR << 16) | (outG << 8) | outB;
    }

    private static int blendSrcOver(int dst, int srcA, int srcR, int srcG, int srcB) {
        if (srcA >= 255) {
            return 0xFF000000 | (srcR << 16) | (srcG << 8) | srcB;
        }
        if (srcA <= 0) return dst;
        final int dstA = (dst >>> 24) & 0xFF;
        if (dstA == 0) {
            return (srcA << 24) | (srcR << 16) | (srcG << 8) | srcB;
        }
        final int dstR = (dst >>> 16) & 0xFF;
        final int dstG = (dst >>> 8) & 0xFF;
        final int dstB = dst & 0xFF;
        final int invSrcA = 255 - srcA;
        final int outA255 = srcA * 255 + dstA * invSrcA;
        if (outA255 <= 0) return Color.TRANSPARENT;
        final int outA = Math.min(255, (outA255 + 127) / 255);
        final int half = outA255 >> 1;
        final int outR = Math.min(255, (srcR * srcA * 255 + dstR * dstA * invSrcA + half) / outA255);
        final int outG = Math.min(255, (srcG * srcA * 255 + dstG * dstA * invSrcA + half) / outA255);
        final int outB = Math.min(255, (srcB * srcA * 255 + dstB * dstA * invSrcA + half) / outA255);
        return (outA << 24) | (outR << 16) | (outG << 8) | outB;
    }
}
