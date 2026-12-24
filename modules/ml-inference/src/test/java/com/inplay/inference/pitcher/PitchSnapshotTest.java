package com.inplay.inference.pitcher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PitchSnapshotTest {

    @Test
    void toFloatArrayPreservesOrder() {
        var s = new PitchSnapshot(0.1, 0.5, 0.0, 0.7, 0.0, 0.33, 0.5);
        float[] arr = s.toFloatArray();
        assertThat(arr).hasSize(7);
        assertThat(arr[0]).isEqualTo(0.1f);
        assertThat(arr[6]).isEqualTo(0.5f);
    }

    @Test
    void rejectsOutOfRange() {
        assertThatThrownBy(() -> new PitchSnapshot(1.5, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("[0,1]");
    }

    @Test
    void rejectsNaN() {
        assertThatThrownBy(() -> new PitchSnapshot(Double.NaN, 0.5, 0.5, 0.5, 0.5, 0.5, 0.5))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("finite");
    }

    @Test
    void boundaryValuesAllowed() {
        var s = new PitchSnapshot(0.0, 1.0, 0.0, 1.0, 0.0, 1.0, 0.0);
        assertThat(s.toFloatArray()).hasSize(7);
    }

    @Test
    void fromRawClipsLikeTrainer() {
        // trainer test_values_outside_nominal_range_are_clipped 와 같은 입력
        var s = PitchSnapshot.fromRaw(105, 118, 7, 11, 0, 3, 5);
        assertThat(s.toFloatArray()).containsExactly(1.0f, 0.0f, 1.0f, 1.0f, 0.0f, 1.0f, 0.5f);
    }
}
