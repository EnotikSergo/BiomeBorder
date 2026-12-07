package com.biomeborders.detection;

public record BorderSegment(int x1, int z1, int x2, int z2, int base, int rise1, int rise2) {

    public float midX() { return (x1 + x2) * 0.5f; }
    public float midZ() { return (z1 + z2) * 0.5f; }
}
