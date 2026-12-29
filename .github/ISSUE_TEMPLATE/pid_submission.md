---
name: Verified GM Mode 22 PID
about: Share a hardware-verified GM Class 2 / Mode 22 DID and scaling formula
title: "[PID]: "
labels: enhancement
assignees: ''
---

## PID / DID Details
- **Sensor Name:** *(e.g., Transmission Fluid Temperature)*
- **Mode & DID Hex:** *(e.g., `22 19 40`)*
- **Header Framing:** *(e.g., Physical PCM `ATSH 6C 10 F1` -> reply `6C F1 10 62 ...`)*
- **Scaling Formula & Units:** *(e.g., `((A - 40) * 1.8) + 32` in °F)*
- **Expected Valid Range:** *(e.g., `-40` to `300` °F)*

## Hardware Verification Proof
- **Tested Vehicle & PCM:** *(e.g., 2000 Chevrolet Silverado 1500 · 5.3L LM7 · GM P01)*
- **OBD-II Adapter:** *(e.g., OBDLink MX+ Bluetooth SPP)*
- **Raw Request / Response Hex:**
  ```text
  > 22 19 40 01
  < 6C F1 10 62 19 40 5A
  ```
