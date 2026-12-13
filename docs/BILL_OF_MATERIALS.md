# Bill Of Materials

Source inventory for the candidate. Resolve container digest and OS notices at build time. This inventory does not establish full license clearance.

* JVM dependencies in [Maven inventory](../qa/evidence/dependencies.txt) and [pom](../pom.xml)
* Mobile pins in [pub lock](../mobile/pubspec.lock)
* OCR dependencies in [requirements](../ocr/requirements.txt) and [model hashes](../ocr/model.sha256)
* Deployment inputs in [Dockerfile](../Dockerfile) and [Compose](../compose.yaml)

- b44584a2fcac4c74fc7fe804d03bceca9e08e8f637c92ce77516c34eb1923cd6  LICENSE
- 55e0d8d6b1d02e46461e43e7389c5b13d16b43fb467cc1e2a0523115389e18a0  orus/ocr.py
- 39b2041c3d5d43c398bf7c5583078e1989e1b6d9480593ad3776d35d50558e32  orus/ocr_model.py
- f2bd4cba23e9c328cf7ec824634e423e191a2c6aacbbf35c62bd79dd70f62f59  det.onnx
- 971cc3580dce8d71ba531d9eb89e1e6f04b498b7e09e6fe08ddd3cd5bac85263  orus_rec.onnx
- 3a6a705201f64e3712785f9cb3d41c9007003846be77c948b2be51908967e255  orus_lm.npz
