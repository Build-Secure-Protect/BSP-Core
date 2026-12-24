package com.mrgregles.bsp_core.relocation.region;

/**
 * The shapes a Base Teleporter's region can take (Q26) and what their three sizes mean (Q68): a Box has width, height and depth; a
 * Cylinder its diameter and length; a Sphere its diameter; a Hexagon its width across the flats and length. Vertical shapes stand
 * up; horizontal ones lie along the core's facing.
 */
public enum Shape {
    BOX(3), CYLINDER_V(2), CYLINDER_H(2), SPHERE(1), HEX_V(2), HEX_H(2);

    /** How many of the three sizes this shape uses. */
    public final int sizes;

    Shape(int sizes) {
        this.sizes = sizes;
    }
}
