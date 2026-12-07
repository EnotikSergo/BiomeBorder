package com.biomeborders.detection;

public record BiomeFace(int x, int y, int z, int axis, int edges, int size) {

    public static final int AXIS_X = 0;
    public static final int AXIS_Y = 1;
    public static final int AXIS_Z = 2;

    public static final int EDGE_U_MIN = 1;
    public static final int EDGE_U_MAX = 2;
    public static final int EDGE_V_MIN = 4;
    public static final int EDGE_V_MAX = 8;
}
