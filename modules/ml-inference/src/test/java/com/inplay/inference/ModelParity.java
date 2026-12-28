package com.inplay.inference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

public record ModelParity(Path model, JsonNode sample) {

    private static final Path DIR = Path.of("src/main/resources/models/synthetic/v1");
    private static final int WARMUP = 1_000;
    private static final int RUNS = 5_000;

    public static ModelParity load(String modelFile, String sampleFile)
            throws IOException, NoSuchAlgorithmException {
        Path model = DIR.resolve(modelFile);
        JsonNode sample = new ObjectMapper().readTree(DIR.resolve(sampleFile).toFile());
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(model));
        assertThat(HexFormat.of().formatHex(digest)).isEqualTo(sample.required("sha256").asText());
        return new ModelParity(model, sample);
    }

    public <T> void verify(String pythonOutput, List<T> inputs, ToDoubleFunction<T> predict) {
        JsonNode expected = sample.required(pythonOutput);
        assertThat(inputs).isNotEmpty().hasSize(expected.size());
        double maxError = 0;
        for (int i = 0; i < inputs.size(); i++) {
            double reference = expected.get(i).doubleValue();
            double actual = predict.applyAsDouble(inputs.get(i));
            assertThat(actual).as("row %d", i).isCloseTo(reference, within(1e-4));
            maxError = Math.max(maxError, Math.abs(actual - reference));
        }

        // 세션·입력 객체 생성은 제외하고 텐서 변환부터 결과 해제까지 한 건씩 잰다.
        for (int i = 0; i < WARMUP; i++) {
            predict.applyAsDouble(inputs.get(i % inputs.size()));
        }
        long[] elapsed = new long[RUNS];
        for (int i = 0; i < RUNS; i++) {
            T input = inputs.get(i % inputs.size());
            long start = System.nanoTime();
            predict.applyAsDouble(input);
            elapsed[i] = System.nanoTime() - start;
        }
        Arrays.sort(elapsed);
        System.out.printf(Locale.ROOT,
                "%s parity n=%d max_abs_error=%.8g warmup=%d runs=%d p50=%.3f us p95=%.3f us%n",
                model.getFileName(), inputs.size(), maxError, WARMUP, RUNS,
                elapsed[RUNS / 2 - 1] / 1e3, elapsed[RUNS * 95 / 100 - 1] / 1e3);
    }
}
