package com.example.bancutscenes.command;

import com.example.bancutscenes.BanCutscenesPlugin;
import com.example.bancutscenes.Cutscene;
import com.example.bancutscenes.CutsceneManager;
import com.example.bancutscenes.CutsceneSession;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.object.ObjectContents;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class BanPanelCommand implements CommandExecutor, Listener {

    public static final String PERMISSION = "bancutscene.banpanel";
    private static final String NONE = "__none";
    private static final String PERMANENT = "__perm";
    private static final Pattern DURATION = Pattern.compile("^(\\d+)(mo|[ywdhms])$");

    private enum Category {

        BAN("ban",   "essentials.ban",       "essentials.ban.exempt",         true,    true,    true),
        KICK("kick", "essentials.kick",      "essentials.kick.exempt",        true,    false,   true),
        MUTE("mute", "essentials.mute",      "essentials.mute.exempt",        false,   true,    true),
        JAIL("jail", "essentials.togglejail", "essentials.togglejail.exempt", false,   true,    false);

        final String id;
        final String essentialsPermission;
        final String exemptPermission;
        final boolean cutscene;
        final boolean duration;
        final boolean reason;

        Category(String id, String essentialsPermission, String exemptPermission,
                 boolean cutscene, boolean duration, boolean reason) {
            this.id = id;
            this.essentialsPermission = essentialsPermission;
            this.exemptPermission = exemptPermission;
            this.cutscene = cutscene;
            this.duration = duration;
            this.reason = reason;
        }
    }

    private enum Undo {
        UNBAN("unban", "essentials.unban"),
        UNMUTE("unmute", "essentials.mute"),
        UNJAIL("unjail", "essentials.togglejail");

        final String id;
        final String essentialsPermission;

        Undo(String id, String essentialsPermission) {
            this.id = id;
            this.essentialsPermission = essentialsPermission;
        }
    }

    private record Entry(UUID id, String name) {}

    private record Pick(boolean ok, Cutscene cutscene) {}

    private record State(boolean muted, boolean jailed) {}

    private final BanCutscenesPlugin plugin;
    private final CutsceneManager manager;
    private final Set<UUID> pickerViewers = new HashSet<>();

    public BanPanelCommand(BanCutscenesPlugin plugin, CutsceneManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.msg("players-only"));
            return true;
        }
        if (!player.hasPermission(PERMISSION)) {
            player.sendMessage(plugin.msg("panel-no-permission"));
            return true;
        }
        openPlayers(player);
        return true;
    }

    private static boolean may(Player p, Category c) {
        return p.hasPermission(PERMISSION) && p.hasPermission(PERMISSION + "." + c.id)
                && p.hasPermission(c.essentialsPermission);
    }

    private static boolean may(Player p, Undo u) {
        return p.hasPermission(PERMISSION) && p.hasPermission(PERMISSION + "." + u.id)
                && p.hasPermission(u.essentialsPermission);
    }

    private static boolean mayUndoAnything(Player p) {
        for (Undo u : Undo.values()) if (may(p, u)) return true;
        return false;
    }

    private void openPlayers(Player executor) {
        List<Player> candidates = new ArrayList<>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!online.equals(executor)) candidates.add(online);
        }
        candidates.sort(Comparator.comparing(Player::getName, String.CASE_INSENSITIVE_ORDER));

        boolean undo = mayUndoAnything(executor);
        if (candidates.isEmpty() && !undo) {
            if (pickerViewers.remove(executor.getUniqueId())) executor.closeDialog();
            executor.sendMessage(plugin.msg("panel-no-players"));
            return;
        }

        List<ActionButton> buttons = new ArrayList<>();
        if (undo) {
            buttons.add(ActionButton.create(plugin.msg("panel-punishments"), null, 150,
                    leaving(executor, () -> openPunishments(executor))));
        }
        for (Player candidate : candidates) {
            UUID id = candidate.getUniqueId();
            Component label = Component.object(ObjectContents.playerHead(id))
                    .append(Component.text(" " + candidate.getName()));
            buttons.add(ActionButton.create(label, null, 150,
                    leaving(executor, () -> openCategories(executor, id))));
        }
        ActionButton exit = ActionButton.create(plugin.msg("panel-cancel"), null, 150,
                DialogAction.customClick((view, audience) ->
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            pickerViewers.remove(executor.getUniqueId());
                            executor.closeDialog();
                        }), ClickCallback.Options.builder().build()));

        pickerViewers.add(executor.getUniqueId());
        show(executor, plugin.msg("panel-title"), List.of(DialogBody.plainMessage(plugin.msg("panel-pick-body"))),
                List.of(), DialogType.multiAction(buttons, exit, 2), false);
    }

    private DialogAction leaving(Player executor, Runnable task) {
        return DialogAction.customClick((view, audience) ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    pickerViewers.remove(executor.getUniqueId());
                    if (executor.isOnline()) task.run();
                }), ClickCallback.Options.builder().build());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        refreshPickers();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pickerViewers.remove(event.getPlayer().getUniqueId());
        refreshPickers();
    }

    private void refreshPickers() {
        if (pickerViewers.isEmpty()) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (UUID id : new ArrayList<>(pickerViewers)) {
                Player viewer = Bukkit.getPlayer(id);
                if (viewer == null || !viewer.isOnline()) {
                    pickerViewers.remove(id);
                    continue;
                }
                openPlayers(viewer);
            }
        });
    }

    private void openCategories(Player executor, UUID targetId) {
        Player target = onlineTarget(executor, targetId);
        if (target == null) return;

        List<ActionButton> buttons = new ArrayList<>();
        boolean allowedButExempt = false;
        for (Category category : Category.values()) {
            if (!may(executor, category)) continue;
            if (target.hasPermission(category.exemptPermission)) {
                allowedButExempt = true;
                continue;
            }
            buttons.add(ActionButton.create(plugin.msg("panel-cat-" + category.id), null, 150,
                    later(executor, () -> openForm(executor, category, targetId))));
        }
        if (buttons.isEmpty()) {
            executor.sendMessage(plugin.msg(allowedButExempt ? "exempt" : "panel-no-permission"));
            return;
        }
        ActionButton back = ActionButton.create(plugin.msg("panel-back"), null, 150,
                later(executor, () -> openPlayers(executor)));

        show(executor, plugin.msg("panel-title"),
                List.of(DialogBody.plainMessage(selected(target.getUniqueId(), target.getName())),
                        DialogBody.plainMessage(plugin.msg("panel-menu-body"))),
                List.of(), DialogType.multiAction(buttons, back, 2));
    }

    private void openForm(Player executor, Category category, UUID targetId) {
        if (!may(executor, category)) {
            executor.sendMessage(plugin.msg("panel-no-permission"));
            return;
        }
        Player target = onlineTarget(executor, targetId);
        if (target == null) return;
        final String targetName = target.getName();

        List<DialogInput> inputs = new ArrayList<>();

        if (category == Category.JAIL) {
            List<String> jails = jails();
            if (jails.isEmpty()) {
                executor.sendMessage(plugin.msg("panel-no-jails"));
                return;
            }
            List<SingleOptionDialogInput.OptionEntry> options = new ArrayList<>();
            for (int i = 0; i < jails.size(); i++) {
                options.add(SingleOptionDialogInput.OptionEntry.create(
                        jails.get(i), Component.text(jails.get(i)), i == 0));
            }
            inputs.add(DialogInput.singleOption("jail", plugin.msg("panel-jail"), options)
                    .width(300).build());
        }

        if (category.reason) {
            inputs.add(DialogInput.text("reason", plugin.msg("panel-reason"))
                    .width(300).initial("").maxLength(128).build());
        }

        if (category.cutscene) {
            List<SingleOptionDialogInput.OptionEntry> cutsceneOptions = new ArrayList<>();
            boolean first = category == Category.BAN;
            for (Cutscene cutscene : manager.all()) {
                if (!CutsceneManager.canUse(executor, cutscene)) continue;
                cutsceneOptions.add(SingleOptionDialogInput.OptionEntry.create(
                        cutscene.id(), Component.text(small(cutscene.displayName())), first));
                first = false;
            }
            cutsceneOptions.add(SingleOptionDialogInput.OptionEntry.create(NONE, plugin.msg("panel-none"), first));
            inputs.add(DialogInput.singleOption("cutscene", plugin.msg("panel-cutscene"), cutsceneOptions)
                    .width(300).build());
        }

        if (category.duration) {
            List<SingleOptionDialogInput.OptionEntry> options = new ArrayList<>();
            options.add(SingleOptionDialogInput.OptionEntry.create(PERMANENT, plugin.msg("panel-permanent"), true));
            if (mayChooseDuration(executor, category)) {
                for (String duration : durations()) {
                    options.add(SingleOptionDialogInput.OptionEntry.create(
                            duration, Component.text(small(prettyDuration(duration))), false));
                }
            }
            inputs.add(DialogInput.singleOption("duration", plugin.msg("panel-" + category.id + "-duration"), options)
                    .width(300).build());
        }

        ActionButton confirm = ActionButton.create(
                plugin.msg("panel-confirm-" + category.id), null, 140,
                DialogAction.customClick((view, audience) -> {
                    String reason = category.reason ? view.getText("reason") : "";
                    String cutsceneId = category.cutscene ? view.getText("cutscene") : null;
                    String durationId = category.duration ? view.getText("duration") : null;
                    String jailId = category == Category.JAIL ? view.getText("jail") : null;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        executor.closeDialog();
                        submit(executor, category, targetId, targetName, reason, cutsceneId, durationId, jailId);
                    });
                }, ClickCallback.Options.builder().build()));
        ActionButton back = ActionButton.create(plugin.msg("panel-back"), null, 140,
                later(executor, () -> openCategories(executor, targetId)));

        show(executor, plugin.msg("panel-title-" + category.id),
                List.of(DialogBody.plainMessage(selected(targetId, targetName)),
                        DialogBody.plainMessage(plugin.msg("panel-body-" + category.id))),
                inputs, DialogType.confirmation(confirm, back));
    }

    private static boolean mayChooseDuration(Player executor, Category category) {
        return category != Category.BAN || executor.hasPermission("essentials.tempban");
    }

    private void openPunishments(Player executor) {
        List<ActionButton> buttons = new ArrayList<>();
        for (Undo undo : Undo.values()) {
            if (!may(executor, undo)) continue;
            buttons.add(ActionButton.create(plugin.msg("panel-cat-" + undo.id), null, 150,
                    later(executor, () -> openUndoList(executor, undo))));
        }
        if (buttons.isEmpty()) {
            executor.sendMessage(plugin.msg("panel-no-permission"));
            return;
        }
        ActionButton back = ActionButton.create(plugin.msg("panel-back"), null, 150,
                later(executor, () -> openPlayers(executor)));

        show(executor, plugin.msg("panel-title"),
                List.of(DialogBody.plainMessage(plugin.msg("panel-punish-body"))),
                List.of(), DialogType.multiAction(buttons, back, 2));
    }

    private void openUndoList(Player executor, Undo undo) {
        if (!may(executor, undo)) {
            executor.sendMessage(plugin.msg("panel-no-permission"));
            return;
        }
        if (undo == Undo.UNBAN) {
            List<Entry> entries = new ArrayList<>();
            for (OfflinePlayer banned : Bukkit.getBannedPlayers()) {
                if (banned.getName() != null) entries.add(new Entry(banned.getUniqueId(), banned.getName()));
            }
            showUndoList(executor, undo, entries);
            return;
        }
        if (!Bukkit.getPluginManager().isPluginEnabled("Essentials")) {
            executor.sendMessage(plugin.msg("panel-needs-essentials"));
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            List<Entry> entries = scanUserdata(undo);
            Bukkit.getScheduler().runTask(plugin, () -> showUndoList(executor, undo, entries));
        });
    }

    private void showUndoList(Player executor, Undo undo, List<Entry> entries) {
        if (!executor.isOnline()) return;
        if (entries.isEmpty()) {
            executor.sendMessage(plugin.msg("panel-nobody-" + undo.id));
            return;
        }
        entries.sort(Comparator.comparing(Entry::name, String.CASE_INSENSITIVE_ORDER));

        List<ActionButton> buttons = new ArrayList<>();
        for (Entry entry : entries) {
            Component label = Component.object(ObjectContents.playerHead(entry.id()))
                    .append(Component.text(" " + entry.name()));
            buttons.add(ActionButton.create(label, null, 150,
                    later(executor, () -> submitUndo(executor, undo, entry))));
        }
        ActionButton back = ActionButton.create(plugin.msg("panel-back"), null, 150,
                later(executor, () -> openPunishments(executor)));

        show(executor, plugin.msg("panel-title"),
                List.of(DialogBody.plainMessage(plugin.msg("panel-list-body-" + undo.id))),
                List.of(), DialogType.multiAction(buttons, back, 2));
    }

    private void submit(Player executor, Category category, UUID targetId, String targetName, String reason,
                        String cutsceneId, String durationId, String jailId) {
        if (!executor.isOnline()) return;
        if (!may(executor, category)) {
            executor.sendMessage(plugin.msg("panel-no-permission"));
            return;
        }

        Player target = Bukkit.getPlayer(targetId);
        if (target == null || !target.getName().equals(targetName)) {
            executor.sendMessage(plugin.msg("target-offline"));
            return;
        }
        if (target.equals(executor)) {
            executor.sendMessage(plugin.msg("self"));
            return;
        }
        if (target.hasPermission(category.exemptPermission)) {
            executor.sendMessage(plugin.msg("exempt"));
            return;
        }

        String duration = null;
        if (category.duration && durationId != null && !durationId.equals(PERMANENT)) {
            if (!durations().contains(durationId)) {
                executor.sendMessage(plugin.msg("panel-invalid-duration"));
                return;
            }
            if (!mayChooseDuration(executor, category)) {
                executor.sendMessage(plugin.msg("panel-no-permission"));
                return;
            }
            duration = durationId;
        }

        String cleaned = reason == null ? "" : reason.replaceAll("[\\r\\n]+", " ").trim();
        boolean essentials = Bukkit.getPluginManager().isPluginEnabled("Essentials");
        String name = target.getName();

        switch (category) {
            case BAN -> {
                if (duration != null && !essentials) {

                    executor.sendMessage(plugin.msg("panel-needs-essentials"));
                    return;
                }
                Pick pick = pickCutscene(executor, cutsceneId);
                if (!pick.ok()) return;
                Cutscene cutscene = pick.cutscene();

                int cutsceneSeconds = Math.max(1, plugin.getConfig().getInt("panel.default-seconds", 6));
                manager.execute(executor, target, cleaned, cutscene, cutsceneSeconds, duration, false);
            }
            case KICK -> {
                Pick pick = pickCutscene(executor, cutsceneId);
                if (!pick.ok()) return;
                int cutsceneSeconds = Math.max(1, plugin.getConfig().getInt("panel.default-seconds", 6));
                boolean started = manager.execute(executor, target, cleaned, pick.cutscene(), cutsceneSeconds, null, true);
                if (started && pick.cutscene() == null) executor.sendMessage(done(category.id, name));
            }
            case MUTE -> {
                if (!essentials) {
                    executor.sendMessage(plugin.msg("panel-needs-essentials"));
                    return;
                }

                if (readState(targetId).muted()) {
                    executor.sendMessage(plugin.msg("panel-already-muted"));
                    return;
                }
                executor.performCommand("essentials:mute " + name
                        + (duration == null ? "" : " " + duration)
                        + (cleaned.isEmpty() ? "" : " " + cleaned));
                executor.sendMessage(done(category.id, name));
            }
            case JAIL -> {
                if (!essentials) {
                    executor.sendMessage(plugin.msg("panel-needs-essentials"));
                    return;
                }
                if (jailId == null || !jails().contains(jailId)) {
                    executor.sendMessage(plugin.msg("panel-no-jails"));
                    return;
                }

                if (readState(targetId).jailed()) {
                    executor.sendMessage(plugin.msg("panel-already-jailed"));
                    return;
                }
                executor.performCommand("essentials:togglejail " + name + " " + jailId
                        + (duration == null ? "" : " " + duration));
                executor.sendMessage(done(category.id, name));
            }
        }
    }

    private void submitUndo(Player executor, Undo undo, Entry entry) {
        if (!executor.isOnline()) return;
        if (!may(executor, undo)) {
            executor.sendMessage(plugin.msg("panel-no-permission"));
            return;
        }
        boolean essentials = Bukkit.getPluginManager().isPluginEnabled("Essentials");

        switch (undo) {
            case UNBAN -> executor.performCommand((essentials ? "essentials:unban " : "pardon ") + entry.name());
            case UNMUTE -> {
                if (!essentials) {
                    executor.sendMessage(plugin.msg("panel-needs-essentials"));
                    return;
                }
                if (!readState(entry.id()).muted()) {
                    executor.sendMessage(plugin.msg("panel-not-muted"));
                    return;
                }
                executor.performCommand("essentials:mute " + entry.name());
            }
            case UNJAIL -> {
                if (!essentials) {
                    executor.sendMessage(plugin.msg("panel-needs-essentials"));
                    return;
                }
                if (!readState(entry.id()).jailed()) {
                    executor.sendMessage(plugin.msg("panel-not-jailed"));
                    return;
                }
                executor.performCommand("essentials:togglejail " + entry.name());
            }
        }
        executor.closeDialog();
        executor.sendMessage(done(undo.id, entry.name()));
    }

    private void show(Player executor, Component title, List<DialogBody> body,
                      List<DialogInput> inputs, DialogType type) {
        show(executor, title, body, inputs, type, true);
    }

    private void show(Player executor, Component title, List<DialogBody> body,
                      List<DialogInput> inputs, DialogType type, boolean escapable) {
        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(escapable)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .inputs(inputs)
                        .build())
                .type(type));
        executor.showDialog(dialog);
    }

    private DialogAction later(Player executor, Runnable task) {
        return DialogAction.customClick((view, audience) ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (executor.isOnline()) task.run();
                }), ClickCallback.Options.builder().build());
    }

    private Pick pickCutscene(Player executor, String cutsceneId) {
        if (cutsceneId == null || cutsceneId.equals(NONE)) return new Pick(true, null);
        Cutscene cutscene = manager.get(cutsceneId);
        if (cutscene == null) {
            executor.sendMessage(plugin.msg("unknown-cutscene"));
            return new Pick(false, null);
        }
        if (!CutsceneManager.canUse(executor, cutscene)) {
            executor.sendMessage(plugin.msg("no-permission"));
            return new Pick(false, null);
        }
        return new Pick(true, cutscene);
    }

    private DialogAction closeAction(Player executor) {
        return DialogAction.customClick((view, audience) ->
                Bukkit.getScheduler().runTask(plugin, executor::closeDialog),
                ClickCallback.Options.builder().build());
    }

    private Component selected(UUID id, String name) {
        return Component.object(ObjectContents.playerHead(id))
                .append(Component.text(" "))
                .append(plugin.msg("panel-selected", Placeholder.unparsed("player", name)));
    }

    private Player onlineTarget(Player executor, UUID targetId) {
        Player target = Bukkit.getPlayer(targetId);
        if (target == null || !target.isOnline()) {
            executor.sendMessage(plugin.msg("target-offline"));
            return null;
        }
        return target;
    }

    private Component done(String actionId, String playerName) {
        return plugin.msg("panel-done",
                Placeholder.component("action", plugin.msg("panel-cat-" + actionId)),
                Placeholder.unparsed("player", playerName));
    }

    private List<String> durations() {
        List<String> result = new ArrayList<>();
        for (String raw : plugin.getConfig().getStringList("panel.durations")) {
            String value = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
            if (DURATION.matcher(value).matches() && !result.contains(value)) {
                result.add(value);
            }
        }
        if (result.isEmpty()) {
            result.addAll(List.of("1h", "6h", "1d", "3d", "7d", "30d"));
        }
        return result;
    }

    private static String small(String text) {
        String from = "abcdefghijklmnopqrstuvwxyz";
        String to = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
        StringBuilder out = new StringBuilder();
        for (char c : text.toCharArray()) {
            int i = from.indexOf(Character.toLowerCase(c));
            out.append(i >= 0 ? to.charAt(i) : c);
        }
        return out.toString();
    }

    private static String prettyDuration(String value) {
        Matcher m = DURATION.matcher(value);
        if (!m.matches()) return value;
        long amount = Long.parseLong(m.group(1));
        String unit = switch (m.group(2)) {
            case "y" -> "year";
            case "mo" -> "month";
            case "w" -> "week";
            case "d" -> "day";
            case "h" -> "hour";
            case "m" -> "minute";
            default -> "second";
        };
        return amount + " " + unit + (amount == 1 ? "" : "s");
    }

    private List<String> jails() {
        List<String> result = new ArrayList<>();
        Plugin essentials = Bukkit.getPluginManager().getPlugin("Essentials");
        if (essentials == null) return result;
        File[] files = new File(essentials.getDataFolder(), "jails").listFiles((dir, n) -> n.endsWith(".yml"));
        if (files == null) return result;
        for (File file : files) {
            String n = file.getName();
            result.add(n.substring(0, n.length() - ".yml".length()));
        }
        result.sort(String.CASE_INSENSITIVE_ORDER);
        return result;
    }

    private List<Entry> scanUserdata(Undo undo) {
        List<Entry> result = new ArrayList<>();
        Plugin essentials = Bukkit.getPluginManager().getPlugin("Essentials");
        if (essentials == null) return result;
        File[] files = new File(essentials.getDataFolder(), "userdata").listFiles((dir, n) -> n.endsWith(".yml"));
        if (files == null) return result;
        for (File file : files) {
            String n = file.getName();
            UUID id;
            try {
                id = UUID.fromString(n.substring(0, n.length() - ".yml".length()));
            } catch (IllegalArgumentException ex) {
                continue;
            }
            YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
            State state = parseState(yaml);
            boolean hit = undo == Undo.UNMUTE ? state.muted() : state.jailed();
            if (!hit) continue;
            String name = yaml.getString("last-account-name");
            if (name == null || name.isBlank()) name = id.toString();
            result.add(new Entry(id, name));
        }
        return result;
    }

    private State readState(UUID id) {
        Plugin essentials = Bukkit.getPluginManager().getPlugin("Essentials");
        if (essentials == null) return new State(false, false);
        File file = new File(essentials.getDataFolder(), "userdata/" + id + ".yml");
        if (!file.isFile()) return new State(false, false);
        return parseState(YamlConfiguration.loadConfiguration(file));
    }

    private static State parseState(YamlConfiguration yaml) {
        long now = System.currentTimeMillis();
        boolean muted = yaml.getBoolean("muted", false);
        long muteUntil = yaml.getLong("timestamps.mute", 0);
        if (muted && muteUntil > 0 && muteUntil < now) muted = false;

        String jail = yaml.getString("jail");
        boolean jailed = jail != null && !jail.isBlank();
        long jailUntil = yaml.getLong("timestamps.jail", 0);
        if (jailed && jailUntil > 0 && jailUntil < now) jailed = false;
        return new State(muted, jailed);
    }
}