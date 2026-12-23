package os.karbyn.messages;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.AttributeSet;
import android.util.Log;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.function.Consumer;

import os.karbyn.messages.protocol.QrReader;

/** Camera preview that reports the text of QR codes. Pictures never leave memory. */
public final class ScannerView extends TextureView implements TextureView.SurfaceTextureListener {
    private static final String TAG = "KarbynMessages";
    private static final int TARGET_PIXELS = 1280 * 960;

    private final QrReader reader = new QrReader();
    private Consumer<String> onText;
    private Runnable onError;
    private HandlerThread thread;
    private Handler handler;
    private CameraDevice camera;
    private ImageReader images;
    private Size size;

    public ScannerView(Context context, AttributeSet attributes) {
        super(context, attributes);
        setSurfaceTextureListener(this);
    }

    /** The callbacks run on the main thread, onText once for every picture with a readable code. */
    void setCallbacks(Consumer<String> onText, Runnable onError) {
        this.onText = onText;
        this.onError = onError;
    }

    /** Portrait only: the sensor's long side is vertical. */
    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(width, width * 4 / 3);
    }

    @Override
    public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
        thread = new HandlerThread("scanner");
        thread.start();
        handler = new Handler(thread.getLooper());
        open(texture);
    }

    @Override
    public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {}

    @Override
    public void onSurfaceTextureUpdated(SurfaceTexture texture) {}

    @Override
    public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
        handler.post(this::close);
        thread.quitSafely();
        return true;
    }

    /** PairActivity shows this view only after the camera permission was granted. */
    @SuppressLint("MissingPermission")
    private void open(SurfaceTexture texture) {
        CameraManager manager = getContext().getSystemService(CameraManager.class);
        try {
            String id = null;
            for (String candidate : manager.getCameraIdList()) {
                Integer facing = manager.getCameraCharacteristics(candidate)
                        .get(CameraCharacteristics.LENS_FACING);
                if (id == null || facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    id = candidate;
                    if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                        break;
                    }
                }
            }
            if (id == null) {
                post(onError);
                return;
            }
            size = chooseSize(manager.getCameraCharacteristics(id));
            texture.setDefaultBufferSize(size.getWidth(), size.getHeight());
            images = ImageReader.newInstance(size.getWidth(), size.getHeight(),
                    ImageFormat.YUV_420_888, 2);
            images.setOnImageAvailableListener(this::read, handler);
            Surface preview = new Surface(texture);
            manager.openCamera(id, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice device) {
                    camera = device;
                    start(preview);
                }

                @Override
                public void onDisconnected(CameraDevice device) {
                    device.close();
                    post(onError);
                }

                @Override
                public void onError(CameraDevice device, int error) {
                    device.close();
                    post(onError);
                }
            }, handler);
        } catch (CameraAccessException | SecurityException e) {
            Log.w(TAG, "camera unavailable: " + e.getClass().getSimpleName());
            post(onError);
        }
    }

    @SuppressWarnings("deprecation")
    private void start(Surface preview) {
        try {
            camera.createCaptureSession(Arrays.asList(preview, images.getSurface()),
                    new CameraCaptureSession.StateCallback() {
                        @Override
                        public void onConfigured(CameraCaptureSession session) {
                            repeat(session, preview);
                        }

                        @Override
                        public void onConfigureFailed(CameraCaptureSession session) {
                            post(onError);
                        }
                    }, handler);
        } catch (CameraAccessException | IllegalStateException e) {
            post(onError);
        }
    }

    private void repeat(CameraCaptureSession session, Surface preview) {
        try {
            CaptureRequest.Builder request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            request.addTarget(preview);
            request.addTarget(images.getSurface());
            request.set(CaptureRequest.CONTROL_AF_MODE,
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            session.setRepeatingRequest(request.build(), null, handler);
        } catch (CameraAccessException | IllegalStateException e) {
            post(onError);
        }
    }

    private void read(ImageReader source) {
        byte[] luminance;
        try (Image image = source.acquireLatestImage()) {
            if (image == null) {
                return;
            }
            Image.Plane plane = image.getPlanes()[0];
            ByteBuffer buffer = plane.getBuffer();
            int stride = plane.getRowStride();
            luminance = new byte[size.getWidth() * size.getHeight()];
            for (int y = 0; y < size.getHeight(); y++) {
                buffer.position(y * stride);
                buffer.get(luminance, y * size.getWidth(), size.getWidth());
            }
        }
        String text = reader.read(luminance, size.getWidth(), size.getHeight());
        if (text != null) {
            post(() -> onText.accept(text));
        }
    }

    private void close() {
        if (camera != null) {
            camera.close();
            camera = null;
        }
        if (images != null) {
            images.close();
            images = null;
        }
    }

    /** The 4:3 size closest to TARGET_PIXELS: enough for the codes and fast to decode. */
    private static Size chooseSize(CameraCharacteristics characteristics) {
        Size best = null;
        for (Size candidate : characteristics.get(
                CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                .getOutputSizes(ImageFormat.YUV_420_888)) {
            if (best == null || distance(candidate) < distance(best)) {
                best = candidate;
            }
        }
        return best;
    }

    private static int distance(Size size) {
        boolean fits = size.getWidth() * 3 == size.getHeight() * 4;
        return Math.abs(size.getWidth() * size.getHeight() - TARGET_PIXELS)
                + (fits ? 0 : 100 * TARGET_PIXELS);
    }
}
