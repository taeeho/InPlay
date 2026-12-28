package com.inplay.inference.winprob;

import com.fasterxml.jackson.databind.JsonNode;
import com.inplay.inference.ModelParity;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WinProbabilityParityTest {

    @Test
    void javaOnnxMatchesPythonExport() throws Exception {
        var parity = ModelParity.load("winprob.onnx", "parity_sample.json");
        List<WinProbabilityFeatures> inputs = new ArrayList<>();
        for (JsonNode row : parity.sample().required("input")) {
            double[] values = new double[row.size()];
            for (int j = 0; j < row.size(); j++) {
                values[j] = row.get(j).asDouble();
            }
            inputs.add(WinProbabilityFeatures.fromArray(values));
        }
        try (var predictor = new WinProbabilityPredictor(parity.model())) {
            parity.verify("lgbm_proba_class1", inputs, predictor::predict);
        }
    }
}
