package com.zenith.backend;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/* JADX INFO: loaded from: classes2.dex */
public final class ZenithCropDialog {

    public interface CropListener {
        void onCropped(Bitmap bitmap);

        void onUseFull(Bitmap bitmap);
    }

    private ZenithCropDialog() {
    }

    public static void show(Context context, final Bitmap bitmap, final CropListener cropListener) {
        if (context == null || bitmap == null || cropListener == null) {
            return;
        }
        float f9 = context.getResources().getDisplayMetrics().density;
        int i9 = (int) (18.0f * f9);
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(i9, i9, i9, i9);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(-14736854);
        gradientDrawable.setCornerRadius(16.0f * f9);
        linearLayout.setBackground(gradientDrawable);
        TextView textView = new TextView(context);
        textView.setText("Crop Avatar");
        textView.setTextColor(-1);
        textView.setTextSize(19.0f);
        textView.setTypeface(null, 1);
        textView.setGravity(17);
        linearLayout.addView(textView);
        TextView textView2 = new TextView(context);
        textView2.setText("Drag to reposition, pinch or slide to zoom");
        textView2.setTextColor(-5196868);
        textView2.setTextSize(12.5f);
        textView2.setGravity(17);
        int i10 = (int) (12.0f * f9);
        textView2.setPadding(0, (int) (4.0f * f9), 0, i10);
        linearLayout.addView(textView2);
        final CropView cropView = new CropView(context, bitmap);
        int iMin = Math.min((int) (context.getResources().getDisplayMetrics().widthPixels * 0.78f), (int) (310.0f * f9));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(iMin, iMin);
        layoutParams.gravity = 1;
        cropView.setLayoutParams(layoutParams);
        linearLayout.addView(cropView);
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(0);
        linearLayout2.setGravity(16);
        int i11 = (int) (6.0f * f9);
        linearLayout2.setPadding(0, i10, 0, i11);
        TextView textView3 = new TextView(context);
        textView3.setText("Zoom");
        textView3.setTextColor(-3091492);
        textView3.setTextSize(13.0f);
        linearLayout2.addView(textView3);
        final SeekBar seekBar = new SeekBar(context);
        seekBar.setMax(300);
        seekBar.setProgress(0);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, -2, 1.0f);
        layoutParams2.leftMargin = (int) (f9 * 8.0f);
        seekBar.setLayoutParams(layoutParams2);
        linearLayout2.addView(seekBar);
        linearLayout.addView(linearLayout2);
        cropView.setOnZoomChangedListener(new CropView.ZoomListener() { // from class: com.zenith.backend.ZenithCropDialog.1
            @Override // com.zenith.backend.ZenithCropDialog.CropView.ZoomListener
            public void onZoomChanged(float f10) {
                int iMax = Math.max(0, Math.min(300, Math.round(f10 * 300.0f)));
                if (Math.abs(seekBar.getProgress() - iMax) > 2) {
                    seekBar.setProgress(iMax);
                }
            }
        });
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() { // from class: com.zenith.backend.ZenithCropDialog.2
            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onProgressChanged(SeekBar seekBar2, int i12, boolean z9) {
                if (z9) {
                    cropView.setNormalizedZoom(i12 / 300.0f);
                }
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStartTrackingTouch(SeekBar seekBar2) {
            }

            @Override // android.widget.SeekBar.OnSeekBarChangeListener
            public void onStopTrackingTouch(SeekBar seekBar2) {
            }
        });
        LinearLayout linearLayout3 = new LinearLayout(context);
        linearLayout3.setOrientation(0);
        linearLayout3.setGravity(17);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(-1, -2);
        layoutParams3.topMargin = (int) (10.0f * f9);
        linearLayout3.setLayoutParams(layoutParams3);
        Button buttonMakeStyledButton = makeStyledButton(context, "Cancel", -13289409, f9);
        Button buttonMakeStyledButton2 = makeStyledButton(context, "Use Full", -13289409, f9);
        Button buttonMakeStyledButton3 = makeStyledButton(context, "Crop", -59580, f9);
        int i12 = (int) (f9 * 44.0f);
        LinearLayout.LayoutParams layoutParams4 = new LinearLayout.LayoutParams(0, i12, 1.0f);
        layoutParams4.rightMargin = i11;
        LinearLayout.LayoutParams layoutParams5 = new LinearLayout.LayoutParams(0, i12, 1.0f);
        layoutParams5.rightMargin = i11;
        LinearLayout.LayoutParams layoutParams6 = new LinearLayout.LayoutParams(0, i12, 1.0f);
        linearLayout3.addView(buttonMakeStyledButton, layoutParams4);
        linearLayout3.addView(buttonMakeStyledButton2, layoutParams5);
        linearLayout3.addView(buttonMakeStyledButton3, layoutParams6);
        linearLayout.addView(linearLayout3);
        final AlertDialog alertDialogCreate = new AlertDialog.Builder(context).setView(linearLayout).setCancelable(true).create();
        if (alertDialogCreate.getWindow() != null) {
            alertDialogCreate.getWindow().setBackgroundDrawable(new ColorDrawable(0));
        }
        buttonMakeStyledButton.setOnClickListener(new View.OnClickListener() { // from class: com.zenith.backend.ZenithCropDialog.3
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                alertDialogCreate.dismiss();
            }
        });
        buttonMakeStyledButton2.setOnClickListener(new View.OnClickListener() { // from class: com.zenith.backend.ZenithCropDialog.4
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                alertDialogCreate.dismiss();
                cropListener.onUseFull(bitmap);
            }
        });
        buttonMakeStyledButton3.setOnClickListener(new View.OnClickListener() { // from class: com.zenith.backend.ZenithCropDialog.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view) {
                Bitmap bitmapRenderCroppedBitmap = cropView.renderCroppedBitmap(512);
                alertDialogCreate.dismiss();
                CropListener cropListener2 = cropListener;
                if (bitmapRenderCroppedBitmap == null) {
                    bitmapRenderCroppedBitmap = bitmap;
                }
                cropListener2.onCropped(bitmapRenderCroppedBitmap);
            }
        });
        alertDialogCreate.show();
    }

    private static Button makeStyledButton(Context context, String str, int i9, float f9) {
        Button button = new Button(context);
        button.setText(str);
        button.setTextColor(-1);
        button.setTextSize(13.5f);
        button.setAllCaps(false);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i9);
        gradientDrawable.setCornerRadius(f9 * 22.0f);
        button.setBackground(gradientDrawable);
        button.setPadding(0, 0, 0, 0);
        return button;
    }

    private static final class CropView extends View {
        private int activePointerId;
        private float baseScale;
        private final Bitmap bmp;
        private final Paint bmpPaint;
        private final Path clipCircle;
        private final Matrix drawMatrix;
        private float lastX;
        private float lastY;
        private final Paint ringPaint;
        private final ScaleGestureDetector scaleDetector;
        private final Paint scrimPaint;
        private float transX;
        private float transY;
        private float zoomFactor;
        private ZoomListener zoomListener;

        interface ZoomListener {
            void onZoomChanged(float f9);
        }

        CropView(Context context, Bitmap bitmap) {
            super(context);
            this.bmpPaint = new Paint(3);
            this.scrimPaint = new Paint(1);
            this.ringPaint = new Paint(1);
            this.clipCircle = new Path();
            this.drawMatrix = new Matrix();
            this.baseScale = 1.0f;
            this.zoomFactor = 1.0f;
            this.transX = 0.0f;
            this.transY = 0.0f;
            this.activePointerId = -1;
            this.bmp = bitmap;
            this.scrimPaint.setColor(-1728053248);
            this.ringPaint.setColor(-855638017);
            this.ringPaint.setStyle(Paint.Style.STROKE);
            this.ringPaint.setStrokeWidth(context.getResources().getDisplayMetrics().density * 2.5f);
            setLayerType(1, null);
            this.scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() { // from class: com.zenith.backend.ZenithCropDialog.CropView.1
                @Override // android.view.ScaleGestureDetector.SimpleOnScaleGestureListener, android.view.ScaleGestureDetector.OnScaleGestureListener
                public boolean onScale(ScaleGestureDetector scaleGestureDetector) {
                    float f9 = CropView.this.zoomFactor;
                    CropView.this.zoomFactor = Math.max(1.0f, Math.min(4.0f, CropView.this.zoomFactor * scaleGestureDetector.getScaleFactor()));
                    float f10 = CropView.this.zoomFactor / f9;
                    float width = CropView.this.getWidth() / 2.0f;
                    float height = CropView.this.getHeight() / 2.0f;
                    CropView.this.transX = ((CropView.this.transX - width) * f10) + width;
                    CropView.this.transY = ((CropView.this.transY - height) * f10) + height;
                    CropView.this.clampTranslation();
                    if (CropView.this.zoomListener != null) {
                        CropView.this.zoomListener.onZoomChanged((CropView.this.zoomFactor - 1.0f) / 3.0f);
                    }
                    CropView.this.invalidate();
                    return true;
                }
            });
        }

        void setOnZoomChangedListener(ZoomListener zoomListener) {
            this.zoomListener = zoomListener;
        }

        void setNormalizedZoom(float f9) {
            float fMax = (Math.max(0.0f, Math.min(1.0f, f9)) * 3.0f) + 1.0f;
            float f10 = this.zoomFactor;
            if (f10 <= 0.0f) {
                return;
            }
            this.zoomFactor = fMax;
            float f11 = this.zoomFactor / f10;
            float width = getWidth() / 2.0f;
            float height = getHeight() / 2.0f;
            this.transX = ((this.transX - width) * f11) + width;
            this.transY = ((this.transY - height) * f11) + height;
            clampTranslation();
            invalidate();
        }

        @Override // android.view.View
        protected void onSizeChanged(int i9, int i10, int i11, int i12) {
            super.onSizeChanged(i9, i10, i11, i12);
            if (i9 <= 0 || i10 <= 0) {
                return;
            }
            float f9 = i9;
            float f10 = i10;
            this.baseScale = Math.max(f9 / this.bmp.getWidth(), f10 / this.bmp.getHeight());
            this.zoomFactor = 1.0f;
            this.transX = (f9 - (this.bmp.getWidth() * this.baseScale)) / 2.0f;
            this.transY = (f10 - (this.bmp.getHeight() * this.baseScale)) / 2.0f;
            clampTranslation();
        }

        private float cropRadius() {
            return Math.min(getWidth(), getHeight()) * 0.46f;
        }

        /* JADX INFO: Access modifiers changed from: private */
        public void clampTranslation() {
            int width = getWidth();
            int height = getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }
            float fCropRadius = cropRadius();
            float f9 = width / 2.0f;
            float f10 = height / 2.0f;
            float f11 = this.baseScale * this.zoomFactor;
            float width2 = this.bmp.getWidth() * f11;
            float height2 = this.bmp.getHeight() * f11;
            float f12 = (f9 + fCropRadius) - width2;
            float f13 = f9 - fCropRadius;
            if (f12 > f13) {
                this.transX = f9 - (width2 / 2.0f);
            } else {
                this.transX = Math.max(f12, Math.min(f13, this.transX));
            }
            float f14 = (f10 + fCropRadius) - height2;
            float f15 = f10 - fCropRadius;
            if (f14 > f15) {
                this.transY = f10 - (height2 / 2.0f);
            } else {
                this.transY = Math.max(f14, Math.min(f15, this.transY));
            }
        }

        @Override // android.view.View
        public boolean onTouchEvent(MotionEvent motionEvent) {
            int iFindPointerIndex;
            this.scaleDetector.onTouchEvent(motionEvent);
            switch (motionEvent.getActionMasked()) {
                case 0:
                    this.lastX = motionEvent.getX();
                    this.lastY = motionEvent.getY();
                    this.activePointerId = motionEvent.getPointerId(0);
                    return true;
                case 1:
                case 3:
                    this.activePointerId = -1;
                    return true;
                case 2:
                    if (!this.scaleDetector.isInProgress() && (iFindPointerIndex = motionEvent.findPointerIndex(this.activePointerId)) >= 0) {
                        float x5 = motionEvent.getX(iFindPointerIndex);
                        float y9 = motionEvent.getY(iFindPointerIndex);
                        this.transX += x5 - this.lastX;
                        this.transY += y9 - this.lastY;
                        clampTranslation();
                        this.lastX = x5;
                        this.lastY = y9;
                        invalidate();
                    }
                    return true;
                case 4:
                case 5:
                default:
                    return super.onTouchEvent(motionEvent);
                case 6:
                    int actionIndex = motionEvent.getActionIndex();
                    if (motionEvent.getPointerId(actionIndex) == this.activePointerId) {
                        int i9 = actionIndex == 0 ? 1 : 0;
                        if (i9 < motionEvent.getPointerCount()) {
                            this.lastX = motionEvent.getX(i9);
                            this.lastY = motionEvent.getY(i9);
                            this.activePointerId = motionEvent.getPointerId(i9);
                        }
                    }
                    return true;
            }
        }

        @Override // android.view.View
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawColor(-15592422);
            this.drawMatrix.reset();
            float f9 = this.baseScale * this.zoomFactor;
            this.drawMatrix.postScale(f9, f9);
            this.drawMatrix.postTranslate(this.transX, this.transY);
            canvas.drawBitmap(this.bmp, this.drawMatrix, this.bmpPaint);
            float width = getWidth() / 2.0f;
            float height = getHeight() / 2.0f;
            float fCropRadius = cropRadius();
            int iSaveLayer = canvas.saveLayer(0.0f, 0.0f, getWidth(), getHeight(), null);
            canvas.drawRect(0.0f, 0.0f, getWidth(), getHeight(), this.scrimPaint);
            this.clipCircle.reset();
            this.clipCircle.addCircle(width, height, fCropRadius, Path.Direction.CW);
            Paint paint = new Paint(1);
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            canvas.drawPath(this.clipCircle, paint);
            canvas.restoreToCount(iSaveLayer);
            canvas.drawCircle(width, height, fCropRadius, this.ringPaint);
        }

        Bitmap renderCroppedBitmap(int i9) {
            int width = getWidth();
            int height = getHeight();
            if (width <= 0 || height <= 0) {
                return null;
            }
            float f9 = width / 2.0f;
            float f10 = height / 2.0f;
            float fCropRadius = cropRadius();
            float f11 = this.baseScale * this.zoomFactor;
            if (f11 <= 0.0f) {
                return null;
            }
            float f12 = ((f9 - fCropRadius) - this.transX) / f11;
            float f13 = ((f10 - fCropRadius) - this.transY) / f11;
            float f14 = (fCropRadius * 2.0f) / f11;
            Bitmap bitmapCreateBitmap = Bitmap.createBitmap(i9, i9, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmapCreateBitmap);
            Matrix matrix = new Matrix();
            float f15 = i9 / f14;
            matrix.postTranslate(-f12, -f13);
            matrix.postScale(f15, f15);
            canvas.drawColor(0);
            canvas.drawBitmap(this.bmp, matrix, new Paint(3));
            return bitmapCreateBitmap;
        }
    }
}
