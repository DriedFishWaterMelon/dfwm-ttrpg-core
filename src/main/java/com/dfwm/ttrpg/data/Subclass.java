package com.dfwm.ttrpg.data;

import java.util.List;

/**
 * A way to follow a class. All of them come from files, ours included.
 *
 * @param clazz    the id of the class it belongs to
 * @param features with the level each one comes at
 */
public record Subclass(String id, String clazz, String name, String icon, String description, List<Feature> features) {}
