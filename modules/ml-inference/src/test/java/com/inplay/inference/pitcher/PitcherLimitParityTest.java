package com.inplay.inference.pitcher;

import com.fasterxml.jackson.databind.JsonNode;
import com.inplay.inference.ModelParity;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PitcherLimitParityTest {

    @Test
    void javaOnnxMatchesPythonExport() throws Exception {
        var parity = ModelParity.load("pitcher_limit.onnx", "pitcher_limit_parity_sample.json");
        List<PitcherLimitFeatures> inputs = new ArrayList<>();
        int maxSeqLen = parity.sample().required("max_seq_len").asInt();
        for (JsonNode seq : parity.sample().required("input")) {
            List<PitchSnapshot> snapshots = new ArrayList<>();
            for (JsonNode row : seq) {
                snapshots.add(new PitchSnapshot(
                        row.get(0).asDouble(), row.get(1).asDouble(), row.get(2).asDouble(),
                        row.get(3).asDouble(), row.get(4).asDouble(), row.get(5).asDouble(),
                        row.get(6).asDouble()));
            }
            inputs.add(new PitcherLimitFeatures(maxSeqLen, snapshots));
        }
        try (var predictor = new PitcherLimitPredictor(parity.model())) {
            parity.verify("torch_proba_class1", inputs, predictor::predict);
        }
    }
}
