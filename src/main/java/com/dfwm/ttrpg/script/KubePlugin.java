package com.dfwm.ttrpg.script;

import dev.latvian.mods.kubejs.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.BindingsEvent;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.util.ConsoleJS;

/** Gives scripts the word TTRPG. Only loaded when KubeJS is there: kubejs.plugins.txt names it, and nothing else may. */
public final class KubePlugin extends KubeJSPlugin {
    @Override
    public void registerBindings(BindingsEvent event) {
        if (event.getType() != ScriptType.SERVER) return;
        Scripts.restart(ConsoleJS.SERVER::error);
        event.add("TTRPG", new Scripts());
    }
}
