package com.newstrust.domain.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Inspetor deterministico de procedencia e midia sintetica (C2PA Content Credentials
 * e marcadores EXIF/XMP/PNG-chunk de geradores de IA e editores de imagem).
 * <p>
 * Nao depende de bibliotecas nativas: analisa os metadados em texto contidos nos
 * primeiros 512 KB do arquivo binario de imagem (PNG tEXt/iTXt, JPEG APP1/APP11 JUMBF,
 * WebP XMP/EXIF).
 */
public class MediaProvenanceInspector {

    private static final int MAX_INSPECT_BYTES = 512 * 1024;

    private static final List<String> C2PA_MARKERS = List.of(
            "c2pa.assertions", "c2pa.actions", "c2pa.claim", "jumbc2pa", "contentauth", "urn:uuid:c2pa"
    );

    private static final List<GeneratorSignature> AI_GENERATOR_SIGNATURES = List.of(
            new GeneratorSignature("midjourney", "Midjourney"),
            new GeneratorSignature("dall-e", "DALL-E"),
            new GeneratorSignature("dall·e", "DALL-E"),
            new GeneratorSignature("stable diffusion", "Stable Diffusion"),
            new GeneratorSignature("automatic1111", "Stable Diffusion (AUTOMATIC1111)"),
            new GeneratorSignature("comfyui", "Stable Diffusion (ComfyUI)"),
            new GeneratorSignature("adobe firefly", "Adobe Firefly"),
            new GeneratorSignature("trainedalgorithmicmedia", "C2PA DigitalSourceType: mídia gerada por IA"),
            new GeneratorSignature("compositewithtrainedalgorithmicmedia", "C2PA DigitalSourceType: composição com IA"),
            new GeneratorSignature("synthid", "Google SynthID"),
            new GeneratorSignature("google imagen", "Google Imagen"),
            new GeneratorSignature("ai generated", "Marcador explícito de imagem gerada por IA")
    );

    private static final List<GeneratorSignature> EDITOR_SIGNATURES = List.of(
            new GeneratorSignature("adobe photoshop", "Adobe Photoshop"),
            new GeneratorSignature("gimp ", "GIMP")
    );

    public ProvenanceReport inspect(byte[] imageBytes) {
        if (imageBytes == null || imageBytes.length == 0) {
            return new ProvenanceReport(false, false, List.of(), List.of());
        }
        int len = Math.min(imageBytes.length, MAX_INSPECT_BYTES);
        String rawLatin = new String(imageBytes, 0, len, StandardCharsets.ISO_8859_1)
                .toLowerCase(Locale.ROOT);

        boolean hasC2pa = false;
        for (String marker : C2PA_MARKERS) {
            if (rawLatin.contains(marker)) {
                hasC2pa = true;
                break;
            }
        }

        Set<String> warnings = new LinkedHashSet<>();
        List<String> positiveSignals = new ArrayList<>();
        boolean aiDetected = false;

        for (GeneratorSignature sig : AI_GENERATOR_SIGNATURES) {
            if (rawLatin.contains(sig.token())) {
                aiDetected = true;
                warnings.add("Metadados de mídia sintética detectados na imagem (" + sig.label()
                        + "): trate o conteúdo visual com cautela redobrada.");
            }
        }

        for (GeneratorSignature editor : EDITOR_SIGNATURES) {
            if (rawLatin.contains(editor.token())) {
                warnings.add("Metadados EXIF/XMP indicam edição prévia em software gráfico (" + editor.label() + ").");
            }
        }

        if (hasC2pa && !aiDetected) {
            positiveSignals.add("Credenciais de procedência C2PA (Content Credentials) detectadas nos metadados da imagem.");
        } else if (hasC2pa) {
            positiveSignals.add("Credenciais C2PA presentes nos metadados indicando histórico de geração sintética.");
        }

        return new ProvenanceReport(hasC2pa, aiDetected, List.copyOf(warnings), List.copyOf(positiveSignals));
    }

    public record ProvenanceReport(
            boolean hasC2paCredentials,
            boolean syntheticMediaMarkerDetected,
            List<String> warnings,
            List<String> positiveSignals
    ) {
    }

    private record GeneratorSignature(String token, String label) {
    }
}
