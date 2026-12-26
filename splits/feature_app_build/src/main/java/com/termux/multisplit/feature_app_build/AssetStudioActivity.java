package com.termux.multisplit.feature_app_build;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Asset Studio: makes launcher icons and drawables from images or vector XML,
 * with shape, background color, foreground scale and rounded corner controls.
 * Ported from AndroidCodeStudio's AssetStudioActivity (GPL-3.0) into the
 * MultiSplit App Build split using framework views only.
 */
public final class AssetStudioActivity extends Activity {
    static final String EXTRA_REPO = "asset_studio_repo";
    static final String EXTRA_MODULE = "asset_studio_module";

    private static final String PREFS = "asset_studio_prefs";
    private static final String PREF_REPO = "repo_path";
    private static final String PREF_MODULE = "module_path";
    private static final String APP_BUILD_PREFS = "app_build_prefs";
    private static final String APP_BUILD_REPO = "repo_path";
    private static final String TERMUX_HOME = "/data/data/com.termux/files/home";
    private static final String DEFAULT_REPO = TERMUX_HOME + "/termux-agent-launcher-prototype";
    private static final String SPLIT_LAB_REPO = TERMUX_HOME + "/workspace/split-lab";

    private static final int REQUEST_IMAGE = 3001;
    private static final int REQUEST_XML = 3002;
    private static final int REQUEST_MATERIAL_ICON = 3003;

    private static final int BACKGROUND = Color.parseColor("#121212");
    private static final int SURFACE = Color.parseColor("#1A1A1A");
    private static final int FIELD = Color.parseColor("#252525");
    private static final int TEXT = Color.parseColor("#F3F4F6");
    private static final int MUTED = Color.parseColor("#9CA3AF");
    private static final int BORDER = Color.parseColor("#333333");
    private static final int ACCENT = Color.parseColor("#6D28D9");
    private static final int ACCENT_SELECTED = Color.parseColor("#8B5CF6");

    private static final int SHAPE_CIRCLE = 0;
    private static final int SHAPE_SQUARE = 1;
    private static final int SHAPE_ROUNDED = 2;

    private EditText repoEdit;
    private EditText moduleEdit;
    private ImageView previewView;
    private TextView previewCaption;
    private EditText iconNameInput;
    private Button circleButton;
    private Button squareButton;
    private Button roundedButton;
    private Button colorButton;
    private View colorPreview;
    private SeekBar scaleSeek;
    private TextView scaleValue;
    private SeekBar cornersSeek;
    private TextView cornersValue;
    private TextView resultView;

    private Bitmap selectedImage;
    private String selectedXml;
    private int currentShape = SHAPE_CIRCLE;
    private int backgroundColor = Color.parseColor("#FF6200EE");
    private float foregroundScale = 0.9f;
    private float roundedCorners = 0f;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildPage());
        SharedPreferences prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String repo = getIntent().getStringExtra(EXTRA_REPO);
        if (repo == null || repo.trim().isEmpty()) repo = prefs.getString(PREF_REPO, null);
        if (repo == null || repo.trim().isEmpty()) repo = defaultRepoPath();
        repoEdit.setText(repo);
        String module = getIntent().getStringExtra(EXTRA_MODULE);
        if (module == null || module.trim().isEmpty()) module = prefs.getString(PREF_MODULE, "app");
        moduleEdit.setText(module);
        updateShapeButtons();
        updateColorPreview();
        updatePreview();
    }

    @Override
    protected void onPause() {
        saveTarget();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (previewView != null) previewView.setImageDrawable(null);
    }

    private String defaultRepoPath() {
        if (new File(DEFAULT_REPO).isDirectory()) return DEFAULT_REPO;
        if (new File(SPLIT_LAB_REPO).isDirectory()) return SPLIT_LAB_REPO;
        return TERMUX_HOME;
    }

    private View buildPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BACKGROUND);

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12), dp(8), dp(12), dp(8));

        TextView back = new TextView(this);
        back.setText("< Back");
        back.setTextColor(TEXT);
        back.setTextSize(15f);
        back.setPadding(dp(8), dp(8), dp(8), dp(8));
        back.setOnClickListener(v -> finish());
        topBar.addView(back);

        TextView title = new TextView(this);
        title.setText("Asset Studio");
        title.setTextColor(TEXT);
        title.setTextSize(20f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        titleParams.setMarginStart(dp(8));
        topBar.addView(title, titleParams);
        page.addView(topBar);

        View divider = new View(this);
        divider.setBackgroundColor(BORDER);
        page.addView(divider, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(14), dp(18), dp(28));

        TextView intro = new TextView(this);
        intro.setText("Drawable & icon maker. Generates PNG icons from an image or vector XML into a repo module's res/ folder.");
        intro.setTextColor(MUTED);
        intro.setTextSize(13f);
        content.addView(intro);

        content.addView(sectionLabel("Target"));
        repoEdit = makeField("Cloned repository path");
        content.addView(repoEdit, fieldParams());
        moduleEdit = makeField("app or splits/feature_xyz");
        content.addView(moduleEdit, fieldParams());
        TextView targetHint = new TextView(this);
        targetHint.setText("Module path relative to the repo. Use app for the base, or splits/feature_app_build for a split.");
        targetHint.setTextColor(MUTED);
        targetHint.setTextSize(12f);
        targetHint.setPadding(0, dp(6), 0, 0);
        content.addView(targetHint);

        content.addView(sectionLabel("Preview"));
        LinearLayout previewCard = new LinearLayout(this);
        previewCard.setOrientation(LinearLayout.VERTICAL);
        previewCard.setGravity(Gravity.CENTER_HORIZONTAL);
        previewCard.setPadding(dp(16), dp(16), dp(16), dp(14));
        previewCard.setBackground(rounded(SURFACE, dp(14), BORDER, dp(1)));

        previewView = new ImageView(this);
        previewView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        previewView.setBackground(rounded(FIELD, dp(14), BORDER, dp(1)));
        previewView.setPadding(dp(8), dp(8), dp(8), dp(8));
        previewCard.addView(previewView, new LinearLayout.LayoutParams(dp(128), dp(128)));

        previewCaption = new TextView(this);
        previewCaption.setTextColor(MUTED);
        previewCaption.setTextSize(12f);
        previewCaption.setGravity(Gravity.CENTER);
        previewCaption.setPadding(0, dp(10), 0, 0);
        previewCard.addView(previewCaption);
        content.addView(previewCard, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        content.addView(sectionLabel("Source"));
        LinearLayout sourceRow = new LinearLayout(this);
        sourceRow.setOrientation(LinearLayout.HORIZONTAL);
        Button selectImage = makeButton("Select Image");
        selectImage.setOnClickListener(v -> pickImage());
        sourceRow.addView(selectImage, weightedParams(true));
        Button loadXml = makeButton("Load XML");
        loadXml.setOnClickListener(v -> pickXml());
        sourceRow.addView(loadXml, weightedParams(false));
        content.addView(sourceRow, rowParams());

        Button pasteXml = makeButton("Paste Vector XML");
        pasteXml.setOnClickListener(v -> showPasteXmlDialog());
        content.addView(pasteXml, buttonParams());

        Button materialIcons = makeButton("Browse Material Icons");
        materialIcons.setOnClickListener(v -> openMaterialIcons());
        content.addView(materialIcons, buttonParams());

        TextView sourceHint = new TextView(this);
        sourceHint.setText("Choose a PNG/image or a vector drawable XML. Material Icons ships thousands of ready vectors.");
        sourceHint.setTextColor(MUTED);
        sourceHint.setTextSize(12f);
        sourceHint.setPadding(0, dp(6), 0, 0);
        content.addView(sourceHint);

        content.addView(sectionLabel("Icon Settings"));
        TextView nameLabel = new TextView(this);
        nameLabel.setText("Icon Name");
        nameLabel.setTextColor(TEXT);
        nameLabel.setTextSize(13f);
        content.addView(nameLabel);
        iconNameInput = makeField("ic_my_icon");
        iconNameInput.setText("ic_my_icon");
        content.addView(iconNameInput, fieldParams());

        TextView shapeLabel = new TextView(this);
        shapeLabel.setText("Shape");
        shapeLabel.setTextColor(TEXT);
        shapeLabel.setTextSize(13f);
        shapeLabel.setPadding(0, dp(14), 0, dp(6));
        content.addView(shapeLabel);
        LinearLayout shapeRow = new LinearLayout(this);
        shapeRow.setOrientation(LinearLayout.HORIZONTAL);
        circleButton = makeShapeButton("Circle");
        circleButton.setOnClickListener(v -> {
            currentShape = SHAPE_CIRCLE;
            updateShapeButtons();
            updatePreview();
        });
        shapeRow.addView(circleButton, weightedParams(true));
        squareButton = makeShapeButton("Square");
        squareButton.setOnClickListener(v -> {
            currentShape = SHAPE_SQUARE;
            updateShapeButtons();
            updatePreview();
        });
        shapeRow.addView(squareButton, weightedParams(true));
        roundedButton = makeShapeButton("Rounded");
        roundedButton.setOnClickListener(v -> {
            currentShape = SHAPE_ROUNDED;
            updateShapeButtons();
            updatePreview();
        });
        shapeRow.addView(roundedButton, weightedParams(false));
        content.addView(shapeRow, rowParams());

        TextView colorLabel = new TextView(this);
        colorLabel.setText("Background Color");
        colorLabel.setTextColor(TEXT);
        colorLabel.setTextSize(13f);
        colorLabel.setPadding(0, dp(14), 0, dp(6));
        content.addView(colorLabel);
        LinearLayout colorRow = new LinearLayout(this);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        colorRow.setGravity(Gravity.CENTER_VERTICAL);
        colorPreview = new View(this);
        colorRow.addView(colorPreview, new LinearLayout.LayoutParams(dp(42), dp(42)));
        colorButton = makeButton("Choose Color");
        colorButton.setOnClickListener(v -> ColorPickerDialog.show(
            this, backgroundColor, color -> {
                backgroundColor = color;
                updateColorPreview();
                updatePreview();
            }));
        colorRow.addView(colorButton, weightedParamsWithStartMargin(true, dp(12)));
        content.addView(colorRow, rowParams());

        SeekBar.OnSeekBarChangeListener seekListener = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (seekBar == null) return;
                if (seekBar == scaleSeek) {
                    foregroundScale = (50 + progress) / 100f;
                    if (scaleValue != null) {
                        scaleValue.setText((50 + progress) + "%");
                    }
                } else if (seekBar == cornersSeek) {
                    roundedCorners = progress / 100f;
                    if (cornersValue != null) {
                        cornersValue.setText(progress + "%");
                    }
                }
                updatePreview();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        };

        LinearLayout scaleHeader = new LinearLayout(this);
        scaleHeader.setOrientation(LinearLayout.HORIZONTAL);
        scaleHeader.setGravity(Gravity.CENTER_VERTICAL);
        scaleHeader.setPadding(0, dp(14), 0, 0);
        TextView scaleLabel = new TextView(this);
        scaleLabel.setText("Foreground Scale");
        scaleLabel.setTextColor(TEXT);
        scaleLabel.setTextSize(13f);
        scaleHeader.addView(scaleLabel, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        scaleValue = new TextView(this);
        scaleValue.setText("90%");
        scaleValue.setTextColor(MUTED);
        scaleValue.setTextSize(13f);
        scaleHeader.addView(scaleValue);
        content.addView(scaleHeader);

        scaleSeek = new SeekBar(this);
        scaleSeek.setMax(50);
        scaleSeek.setProgress(40);
        scaleSeek.setOnSeekBarChangeListener(seekListener);
        content.addView(scaleSeek, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout cornersHeader = new LinearLayout(this);
        cornersHeader.setOrientation(LinearLayout.HORIZONTAL);
        cornersHeader.setGravity(Gravity.CENTER_VERTICAL);
        cornersHeader.setPadding(0, dp(6), 0, 0);
        TextView cornersLabel = new TextView(this);
        cornersLabel.setText("Rounded Corners");
        cornersLabel.setTextColor(TEXT);
        cornersLabel.setTextSize(13f);
        cornersHeader.addView(cornersLabel, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        cornersValue = new TextView(this);
        cornersValue.setText("0%");
        cornersValue.setTextColor(MUTED);
        cornersValue.setTextSize(13f);
        cornersHeader.addView(cornersValue);
        content.addView(cornersHeader);

        cornersSeek = new SeekBar(this);
        cornersSeek.setMax(100);
        cornersSeek.setProgress(0);
        cornersSeek.setOnSeekBarChangeListener(seekListener);
        content.addView(cornersSeek, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setPadding(0, dp(16), 0, 0);
        Button preview = makeButton("Preview");
        preview.setOnClickListener(v -> {
            if (selectedImage == null && selectedXml == null) {
                Toast.makeText(this, "Select an image or XML file first", Toast.LENGTH_SHORT).show();
                return;
            }
            updatePreview();
            Toast.makeText(this, "Preview updated", Toast.LENGTH_SHORT).show();
        });
        actionRow.addView(preview, weightedParams(true));
        Button generate = makeButton("Generate Icons");
        generate.setBackground(rounded(ACCENT, dp(12), ACCENT_SELECTED, dp(1)));
        generate.setOnClickListener(v -> promptGenerate());
        actionRow.addView(generate, weightedParams(false));
        content.addView(actionRow, rowParams());

        resultView = new TextView(this);
        resultView.setTextColor(Color.parseColor("#93C5FD"));
        resultView.setTextSize(12f);
        resultView.setPadding(0, dp(10), 0, 0);
        resultView.setTextIsSelectable(true);
        content.addView(resultView);

        scrollView.addView(content);
        page.addView(scrollView, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        return page;
    }

    private void pickImage() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(intent, "Select Image"), REQUEST_IMAGE);
        } catch (Exception exception) {
            Toast.makeText(this, "No file picker available", Toast.LENGTH_SHORT).show();
        }
    }

    private void pickXml() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra(Intent.EXTRA_MIME_TYPES,
            new String[]{"text/xml", "application/xml", "text/plain"});
        try {
            startActivityForResult(Intent.createChooser(intent, "Load Vector XML"), REQUEST_XML);
        } catch (Exception exception) {
            Toast.makeText(this, "No file picker available", Toast.LENGTH_SHORT).show();
        }
    }

    private void openMaterialIcons() {
        Intent intent = new Intent(this, MaterialIconsActivity.class);
        intent.putExtra(MaterialIconsActivity.EXTRA_REPO, repoEdit.getText().toString().trim());
        intent.putExtra(MaterialIconsActivity.EXTRA_MODULE, moduleEdit.getText().toString().trim());
        intent.putExtra(MaterialIconsActivity.EXTRA_PICK_VECTOR, true);
        startActivityForResult(intent, REQUEST_MATERIAL_ICON);
    }

    private void showPasteXmlDialog() {
        EditText input = new EditText(this);
        input.setTextSize(13f);
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        input.setHint("<vector xmlns:android=...> ... </vector>");
        input.setTypeface(Typeface.MONOSPACE);
        input.setInputType(InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setMinLines(6);
        input.setMaxLines(14);
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        input.setBackground(rounded(FIELD, dp(10), BORDER, dp(1)));
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setPadding(dp(20), dp(8), dp(20), 0);
        wrapper.addView(input, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("Paste Vector XML")
            .setView(wrapper)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Import", null)
            .create();
        dialog.setOnShowListener(ignored ->
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String xml = input.getText().toString().trim();
                if (xml.isEmpty()) {
                    Toast.makeText(this, "Paste vector XML first", Toast.LENGTH_SHORT).show();
                    return;
                }
                Bitmap test = VectorUtils.renderXml(xml, 96, null, VectorUtils.DEFAULT_TINT);
                if (test == null) {
                    Toast.makeText(this, "Failed to parse vector XML", Toast.LENGTH_SHORT).show();
                    return;
                }
                selectedXml = xml;
                selectedImage = null;
                updatePreview();
                dialog.dismiss();
                Toast.makeText(this, "Vector imported", Toast.LENGTH_SHORT).show();
            }));
        dialog.show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK) return;
        if (requestCode == REQUEST_IMAGE && data != null && data.getData() != null) {
            try {
                Bitmap bitmap = decodeBitmap(data.getData(), 1024);
                if (bitmap == null) {
                    Toast.makeText(this, "Could not load image", Toast.LENGTH_SHORT).show();
                    return;
                }
                selectedImage = bitmap;
                selectedXml = null;
                updatePreview();
            } catch (Exception exception) {
                Toast.makeText(this, "Error loading image: " + exception.getMessage(),
                    Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQUEST_XML && data != null && data.getData() != null) {
            try {
                String xml = readText(data.getData());
                if (xml == null || xml.trim().isEmpty()) {
                    Toast.makeText(this, "Failed to read XML content", Toast.LENGTH_SHORT).show();
                    return;
                }
                Bitmap test = VectorUtils.renderXml(xml, 96, null, VectorUtils.DEFAULT_TINT);
                if (test == null) {
                    Toast.makeText(this, "Failed to parse vector XML", Toast.LENGTH_SHORT).show();
                    return;
                }
                selectedXml = xml;
                selectedImage = null;
                updatePreview();
                Toast.makeText(this, "XML loaded", Toast.LENGTH_SHORT).show();
            } catch (Exception exception) {
                Toast.makeText(this, "Error loading XML: " + exception.getMessage(),
                    Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQUEST_MATERIAL_ICON && data != null) {
            String xml = data.getStringExtra(MaterialIconsActivity.EXTRA_RESULT_XML);
            String iconName = data.getStringExtra(MaterialIconsActivity.EXTRA_RESULT_NAME);
            if (xml != null && !xml.trim().isEmpty()) {
                selectedXml = xml;
                selectedImage = null;
                String currentName = iconNameInput.getText().toString().trim();
                if (iconName != null && !iconName.trim().isEmpty()
                    && (currentName.isEmpty() || "ic_my_icon".equals(currentName))) {
                    iconNameInput.setText("ic_" + iconName.trim());
                }
                updatePreview();
                Toast.makeText(this, "Vector imported from Material Icons", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private Bitmap decodeBitmap(Uri uri, int maxDimension) throws Exception {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, bounds);
        }
        int sample = 1;
        int largest = Math.max(bounds.outWidth, bounds.outHeight);
        while (largest / sample > maxDimension) {
            sample *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(in, null, options);
        }
    }

    private String readText(Uri uri) throws Exception {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private Bitmap sourceBitmap() {
        if (selectedXml != null) {
            return VectorUtils.renderXml(selectedXml, 512, null, VectorUtils.DEFAULT_TINT);
        }
        return selectedImage;
    }

    private void updatePreview() {
        if (previewView == null || previewCaption == null) return;
        Bitmap source = sourceBitmap();
        if (source == null) {
            previewView.setImageDrawable(null);
            previewCaption.setText("No source selected");
            return;
        }
        Bitmap preview = createFinalIcon(source, 320);
        previewView.setImageBitmap(preview);
        String shapeName = currentShape == SHAPE_CIRCLE ? "Circle"
            : currentShape == SHAPE_SQUARE ? "Square" : "Rounded";
        String sourceName = selectedXml != null ? "Vector XML" : "Image";
        previewCaption.setText(sourceName + " · " + shapeName + " · "
            + (int) (foregroundScale * 100) + "% · corners " + (int) (roundedCorners * 100) + "%");
    }

    private Bitmap createFinalIcon(Bitmap originalBitmap, int size) {
        Bitmap result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(result);

        Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        backgroundPaint.setColor(backgroundColor);
        backgroundPaint.setStyle(Paint.Style.FILL);
        drawShape(canvas, backgroundPaint, size);

        int foregroundSize = Math.max(1, (int) (size * foregroundScale));
        Bitmap scaledBitmap = Bitmap.createScaledBitmap(
            originalBitmap, foregroundSize, foregroundSize, true);
        float left = (size - foregroundSize) / 2f;
        float top = (size - foregroundSize) / 2f;

        Bitmap maskBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas maskCanvas = new Canvas(maskBitmap);
        Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        maskPaint.setColor(Color.BLACK);
        maskPaint.setStyle(Paint.Style.FILL);
        drawShape(maskCanvas, maskPaint, size);

        Bitmap maskedBitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas maskedCanvas = new Canvas(maskedBitmap);
        maskedCanvas.drawBitmap(scaledBitmap, left, top, null);
        Paint xferPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        xferPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        maskedCanvas.drawBitmap(maskBitmap, 0f, 0f, xferPaint);

        canvas.drawBitmap(maskedBitmap, 0f, 0f, null);
        return result;
    }

    private void drawShape(Canvas canvas, Paint paint, int size) {
        if (currentShape == SHAPE_CIRCLE) {
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        } else if (currentShape == SHAPE_SQUARE) {
            canvas.drawRect(0f, 0f, size, size, paint);
        } else {
            float cornerRadius = roundedCorners * size;
            canvas.drawRoundRect(0f, 0f, size, size, cornerRadius, cornerRadius, paint);
        }
    }

    private void promptGenerate() {
        if (sourceBitmap() == null) {
            Toast.makeText(this, "Please select an image or XML file first", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] locations = {"drawable", "mipmap"};
        final int[] selected = {0};
        new AlertDialog.Builder(this)
            .setTitle("Save to")
            .setSingleChoiceItems(locations, 0, (dialog, which) -> selected[0] = which)
            .setPositiveButton("Generate", (dialog, which) ->
                generateToLocation(selected[0] == 1))
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void generateToLocation(boolean useMipmap) {
        String repoText = repoEdit.getText().toString().trim();
        if (repoText.startsWith("~")) {
            repoText = TERMUX_HOME + repoText.substring(1);
        }
        File repoDir = new File(repoText);
        if (!repoDir.isDirectory()) {
            Toast.makeText(this, "Repo folder not found: " + repoText, Toast.LENGTH_LONG).show();
            return;
        }
        String moduleText = moduleEdit.getText().toString().trim();
        while (moduleText.startsWith("/")) moduleText = moduleText.substring(1);
        while (moduleText.endsWith("/")) moduleText = moduleText.substring(0, moduleText.length() - 1);
        if (moduleText.isEmpty()) moduleText = "app";
        if (moduleText.contains("..")) {
            Toast.makeText(this, "Invalid module path", Toast.LENGTH_SHORT).show();
            return;
        }
        saveTarget();
        Bitmap source = sourceBitmap();
        if (source == null) {
            Toast.makeText(this, "Please select an image or XML file first", Toast.LENGTH_SHORT).show();
            return;
        }
        String iconName = sanitizeResourceName(iconNameInput.getText().toString());
        iconNameInput.setText(iconName);

        try {
            File resDir = new File(repoDir, moduleText + "/src/main/res");
            String base = useMipmap ? "mipmap" : "drawable";
            File baseDir = new File(resDir, base);
            if (!baseDir.mkdirs() && !baseDir.isDirectory()) {
                Toast.makeText(this, "Could not create " + baseDir, Toast.LENGTH_LONG).show();
                return;
            }
            int generated = 0;

            writePng(createFinalIcon(source, 96), new File(baseDir, iconName + ".png"));
            generated++;

            String[] densities = {"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"};
            int[] sizes = {48, 72, 96, 144, 192};
            for (int i = 0; i < densities.length; i++) {
                File densityDir = new File(resDir, base + "-" + densities[i]);
                if (!densityDir.mkdirs() && !densityDir.isDirectory()) {
                    throw new IllegalStateException("Could not create " + densityDir);
                }
                writePng(createFinalIcon(source, sizes[i]), new File(densityDir, iconName + ".png"));
                generated++;
            }
            String targetPath = repoDir.getName() + "/" + moduleText + "/src/main/res/" + base;
            String message = "Generated " + generated + " icons in " + targetPath;
            resultView.setText(message);
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        } catch (Exception exception) {
            Toast.makeText(this, "Error generating icons: " + exception.getMessage(),
                Toast.LENGTH_LONG).show();
        }
    }

    private static void writePng(Bitmap bitmap, File file) throws Exception {
        try (FileOutputStream out = new FileOutputStream(file)) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw new IllegalStateException("PNG encode failed for " + file.getName());
            }
        }
    }

    private static String sanitizeResourceName(String raw) {
        String value = raw == null ? "" : raw.trim().toLowerCase();
        if (value.endsWith(".png")) value = value.substring(0, value.length() - 4);
        value = value.replaceAll("[^a-z0-9_]+", "_");
        value = value.replaceAll("_+", "_");
        while (value.startsWith("_")) value = value.substring(1);
        while (value.endsWith("_")) value = value.substring(0, value.length() - 1);
        if (value.isEmpty()) return "ic_my_icon";
        if (Character.isDigit(value.charAt(0))) return "ic_" + value;
        return value;
    }

    private void saveTarget() {
        if (repoEdit == null || moduleEdit == null) return;
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(PREF_REPO, repoEdit.getText().toString().trim())
            .putString(PREF_MODULE, moduleEdit.getText().toString().trim())
            .apply();
    }

    private void updateShapeButtons() {
        styleShapeButton(circleButton, currentShape == SHAPE_CIRCLE);
        styleShapeButton(squareButton, currentShape == SHAPE_SQUARE);
        styleShapeButton(roundedButton, currentShape == SHAPE_ROUNDED);
    }

    private void styleShapeButton(Button button, boolean selected) {
        if (button == null) return;
        button.setTextColor(selected ? Color.WHITE : TEXT);
        button.setBackground(rounded(selected ? ACCENT_SELECTED : FIELD, dp(12),
            selected ? ACCENT_SELECTED : BORDER, dp(1)));
    }

    private void updateColorPreview() {
        if (colorPreview == null) return;
        colorPreview.setBackground(rounded(backgroundColor, dp(10), BORDER, dp(1)));
    }

    private TextView sectionLabel(String text) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextColor(MUTED);
        label.setTextSize(12f);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setPadding(0, dp(18), 0, dp(6));
        return label;
    }

    private EditText makeField(String hint) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setTextSize(14f);
        field.setTextColor(TEXT);
        field.setHintTextColor(MUTED);
        field.setHint(hint);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setPadding(dp(12), dp(10), dp(12), dp(10));
        field.setBackground(rounded(FIELD, dp(10), BORDER, dp(1)));
        return field;
    }

    private Button makeButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(14f);
        button.setTextColor(TEXT);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(10), dp(11), dp(10), dp(11));
        button.setMinHeight(dp(46));
        button.setBackground(rounded(FIELD, dp(12), BORDER, dp(1)));
        if (Build.VERSION.SDK_INT >= 21) button.setStateListAnimator(null);
        return button;
    }

    private Button makeShapeButton(String text) {
        Button button = makeButton(text);
        button.setPadding(dp(6), dp(10), dp(6), dp(10));
        return button;
    }

    private LinearLayout.LayoutParams weightedParams(boolean endMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (endMargin) params.setMarginEnd(dp(8));
        return params;
    }

    private LinearLayout.LayoutParams weightedParamsWithStartMargin(boolean endMargin, int startMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        params.setMarginStart(startMargin);
        if (endMargin) params.setMarginEnd(dp(8));
        return params;
    }

    private LinearLayout.LayoutParams fieldParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(6);
        return params;
    }

    private LinearLayout.LayoutParams buttonParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(8);
        return params;
    }

    private LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(8);
        return params;
    }

    private GradientDrawable rounded(int fill, int radius, int strokeColor, int strokeWidth) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(radius);
        shape.setStroke(strokeWidth, strokeColor);
        return shape;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
