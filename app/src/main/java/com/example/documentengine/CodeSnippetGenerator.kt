package com.example.documentengine

import com.example.core.CodeTemplateBundle
import com.example.core.FileCategory

object CodeSnippetGenerator {

    fun generate(category: FileCategory, sourceFormat: String, targetFormat: String): CodeTemplateBundle {
        val src = sourceFormat.lowercase().ifEmpty { "input" }
        val tgt = targetFormat.lowercase().ifEmpty { "output" }
        val isMediaPipeline = category == FileCategory.AUDIO || category == FileCategory.VIDEO ||
            (category == FileCategory.IMAGE && tgt in setOf("gif", "bmp", "ico", "avif"))

        val python = "# Illustrative example — adapt paths and codecs to your pipeline.\n" +
            buildPython(category, src, tgt, isMediaPipeline)
        val node = "// Illustrative example — adapt paths and codecs to your pipeline.\n" +
            buildNode(category, src, tgt, isMediaPipeline)
        val html = "<!-- Illustrative example — adapt paths and codecs to your pipeline. -->\n" +
            buildHtml(category, src, tgt, isMediaPipeline)

        return CodeTemplateBundle(
            category = category,
            sourceFormat = src,
            targetFormat = tgt,
            python = python,
            node = node,
            html = html,
        )
    }

    private fun buildPython(cat: FileCategory, src: String, tgt: String, isFfmpeg: Boolean): String {
        if (isFfmpeg) {
            if (cat == FileCategory.VIDEO) {
                val args = when (tgt) {
                    "gif" -> "\"-vf\", \"fps=10,scale=320:-1\""
                    "m4a", "aac" -> "\"-vn\", \"-c:a\", \"aac\""
                    "wav" -> "\"-vn\", \"-c:a\", \"pcm_s16le\""
                    "mp3" -> "\"-vn\", \"-c:a\", \"libmp3lame\""
                    else -> "\"-c:v\", \"libx264\", \"-c:a\", \"aac\""
                }
                return """# Python Code (ffmpeg)
import subprocess

def convert_video(input_path, output_path):
    subprocess.run(["ffmpeg", "-i", input_path, $args, output_path], check=True)

convert_video("input.$src", "output.$tgt")"""
            }
            return """# Python Code (ffmpeg)
import subprocess

def convert_media(input_path, output_path):
    subprocess.run(["ffmpeg", "-i", input_path, "-y", output_path], check=True)

convert_media("input.$src", "output.$tgt")"""
        }

        if (cat == FileCategory.IMAGE) {
            return """# Python Code (PIL / Pillow)
from PIL import Image

def convert_image(input_path, output_path, quality=90):
    img = Image.open(input_path)
    if "$tgt" in ["jpg", "jpeg"] and img.mode in ("RGBA", "P"):
        img = img.convert("RGB")
    img.save(output_path, format="${tgt.uppercase()}", quality=quality)
    print(f"Converted {input_path} to {output_path}")

convert_image("input.$src", "output.$tgt")"""
        }

        if (cat == FileCategory.DATA) {
            if (tgt == "csv" || tgt == "tsv") {
                val delimiter = if (tgt == "tsv") "\\t" else ","
                if (src == "json") {
                    return """# Python Code (csv module)
import json
import csv

with open("input.$src") as f:
    data = json.load(f)

with open("output.$tgt", "w", newline="") as f:
    writer = csv.writer(f, delimiter="$delimiter")
    if isinstance(data, list) and data:
        writer.writerow(data[0].keys())
        for row in data:
            writer.writerow(row.values())"""
                }
                if (src == "csv" || src == "tsv") {
                    val srcDelim = if (src == "tsv") "\\t" else ","
                    return """# Python Code (csv module)
import csv

with open("input.$src", newline="") as f:
    rows = list(csv.reader(f, delimiter="$srcDelim"))

with open("output.$tgt", "w", newline="") as f:
    csv.writer(f, delimiter="$delimiter").writerows(rows)"""
                }
            }
            if (tgt == "json" && (src == "csv" || src == "tsv")) {
                val srcDelim = if (src == "tsv") "\\t" else ","
                return """# Python Code (csv + json modules)
import csv
import json

with open("input.$src", newline="") as f:
    rows = list(csv.reader(f, delimiter="$srcDelim"))

with open("output.json", "w") as f:
    json.dump(rows, f, indent=2)"""
            }
        }

        return """# Python Code (illustrative example)
# Adapt serialization/parsing for ${cat.id} ($src -> $tgt).
with open("input.$src", encoding="utf-8") as handle:
    content = handle.read()
with open("output.$tgt", "w", encoding="utf-8") as handle:
    handle.write(content)"""
    }

    private fun buildNode(cat: FileCategory, src: String, tgt: String, isFfmpeg: Boolean): String {
        if (isFfmpeg) {
            return """// Node.js Code (fluent-ffmpeg)
import ffmpeg from 'fluent-ffmpeg';

ffmpeg('input.$src')
  .output('output.$tgt')
  .on('end', () => console.log('Conversion finished'))
  .on('error', (err) => console.error('Error:', err))
  .run();"""
        }

        if (cat == FileCategory.IMAGE) {
            val op = when (tgt) {
                "jpg", "jpeg" -> "jpeg({ quality: 90 })"
                "webp" -> "webp({ quality: 85 })"
                "png" -> "png({ compressionLevel: 9 })"
                else -> "$tgt()"
            }
            return """// Node.js Code (Sharp library)
import sharp from 'sharp';

async function convertImage() {
  await sharp('input.$src')
    .$op
    .toFile('output.$tgt');
  console.log('Conversion completed successfully');
}

convertImage();"""
        }

        if (cat == FileCategory.DATA) {
            if (src == "csv" || src == "tsv") {
                val delimiter = if (src == "tsv") "\\t" else ","
                return """// Node.js Code (fs + csv conversion)
import fs from 'fs';

const text = fs.readFileSync('input.$src', 'utf8');
const rows = text.trim().split(/\\r?\\n/).map((line) => line.split('$delimiter'));
console.log(JSON.stringify(rows, null, 2));"""
            }
            return """// Node.js Code (fs + JSON conversion)
import fs from 'fs';

const data = JSON.parse(fs.readFileSync('input.$src', 'utf8'));
console.log(JSON.stringify(data, null, 2));"""
        }

        return """// Node.js Code (fs module)
import { readFile, writeFile } from 'node:fs/promises';

const text = await readFile('input.$src', 'utf8');
await writeFile('output.$tgt', text);"""
    }

    private fun buildHtml(cat: FileCategory, src: String, tgt: String, isFfmpeg: Boolean): String {
        if (isFfmpeg) {
            return """<!-- Offline / Native Media Pipeline Example -->
<!-- FormatShift Android runs codecs locally on-device (no upload). -->
<p>Pipeline: ${cat.id} ($src -> $tgt)</p>"""
        }

        if (cat == FileCategory.IMAGE) {
            val mimeTarget = if (tgt == "jpg") "jpeg" else tgt
            return """<!-- HTML5 + JavaScript Canvas Reference -->
<input type="file" id="fileInput" accept="image/*" />
<canvas id="canvas" style="display:none;"></canvas>

<script>
document.getElementById('fileInput').addEventListener('change', (e) => {
  const file = e.target.files[0];
  const img = new Image();
  img.onload = () => {
    const canvas = document.getElementById('canvas');
    canvas.width = img.width;
    canvas.height = img.height;
    canvas.getContext('2d').drawImage(img, 0, 0);
    const dataUrl = canvas.toDataURL('image/$mimeTarget', 0.9);
    const link = document.createElement('a');
    link.download = 'converted.$tgt';
    link.href = dataUrl;
    link.click();
  };
  img.src = URL.createObjectURL(file);
});
</script>"""
        }

        return """<!-- Client-side JavaScript converter -->
<script>
const input = 'input.$src';
console.log('Converting ' + input + ' to $tgt (${cat.id})');
</script>"""
    }
}
