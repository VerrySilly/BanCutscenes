package com.example.bancutscenes;
import org.bukkit.entity.Player;

public interface Cutscene {
    String id();

    default String displayName() {
        String id = id();
        return id.isEmpty() ? id : Character.toUpperCase(id.charAt(0)) + id.substring(1);
    }

    default int order() {
        return 100;
    }

    String validate(Player executor, Player target);
    void play(CutsceneSession session);
}
