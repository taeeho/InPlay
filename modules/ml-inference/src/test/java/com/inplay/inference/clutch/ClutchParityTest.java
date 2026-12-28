package com.inplay.inference.clutch;

import com.fasterxml.jackson.databind.JsonNode;
import com.inplay.inference.ModelParity;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ClutchParityTest {

    @Test
    void javaOnnxMatchesPythonExport() throws Exception {
        var parity = ModelParity.load("clutch.onnx", "clutch_parity_sample.json");
        List<ClutchFeatures> inputs = new ArrayList<>();
        for (JsonNode row : parity.sample().required("input")) {
            double[] values = new double[row.size()];
            for (int j = 0; j < row.size(); j++) {
                values[j] = row.get(j).asDouble();
            }
            inputs.add(ClutchFeatures.fromArray(values));
        }
        try (var predictor = new ClutchPredictor(parity.model())) {
            parity.verify("lgbm_proba_class1", inputs, predictor::predict);
        }
    }
}
