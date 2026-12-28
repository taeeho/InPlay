"""이진 LightGBM의 숫자 분기를 JVM과 동일한 float32 입력 기준으로 변환한다."""
import numpy as np
from onnxmltools.convert import convert_lightgbm
from onnxmltools.convert.common.data_types import FloatTensorType


def convert(booster, name, n_features):
    model = convert_lightgbm(booster, name=name, zipmap=False,
                             initial_types=[("input", FloatTensorType([None, n_features]))])
    # 변환기가 label의 배치 축만 1로 고정한다.
    model.graph.output[0].type.tensor_type.shape.dim[0].dim_param = "batch"
    tree = next(n for n in model.graph.node if n.op_type == "TreeEnsembleClassifier")
    attrs = {a.name: a for a in tree.attribute}
    keys = zip(attrs["nodes_treeids"].ints, attrs["nodes_nodeids"].ints, strict=True)
    index = {key: i for i, key in enumerate(keys)}
    values = attrs["nodes_values"].floats

    def visit(tree_id, node_id, node):
        if "threshold" not in node:
            return
        i = index[tree_id, node_id]
        threshold = node["threshold"]
        if attrs["nodes_modes"].strings[i] != b"BRANCH_LEQ" or values[i] != float(np.float32(threshold)):
            raise ValueError("unexpected LightGBM split")
        # x <= t 에서 t가 위로 반올림되면 바로 그 float32 값의 분기가 뒤집힌다.
        if values[i] > threshold:
            values[i] = np.nextafter(np.float32(values[i]), np.float32(-np.inf))
        visit(tree_id, attrs["nodes_truenodeids"].ints[i], node["left_child"])
        visit(tree_id, attrs["nodes_falsenodeids"].ints[i], node["right_child"])

    for info in booster.dump_model()["tree_info"]:
        visit(info["tree_index"], 0, info["tree_structure"])
    return model
