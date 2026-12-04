package pl.vouchery;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class Vouchery extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {

    // Sloty w menu kreatora
    private static final int PODGLAD = 4;
    private static final int NAZWA = 10;
    private static final int LORE = 12;
    private static final int KOMENDA = 14;
    private static final int ZAPISZ = 16;
    private static final int INFO = 22;

    private enum Pole { NAZWA, LORE, KOMENDA }

    /** Voucher w trakcie tworzenia. Jest tez "holderem" menu, zeby je rozpoznac. */
    private static final class Szkic implements InventoryHolder {
        final String id;
        ItemStack item;
        final List<String> komendy = new ArrayList<>();
        Inventory menu;

        Szkic(String id) {
            this.id = id;
        }

        @Override
        public Inventory getInventory() {
            return menu;
        }
    }

    private static final class Wpisywanie {
        final Szkic szkic;
        final Pole pole;

        Wpisywanie(Szkic szkic, Pole pole) {
            this.szkic = szkic;
            this.pole = pole;
        }
    }

    private final Map<UUID, Wpisywanie> wpisywanie = new ConcurrentHashMap<>();
    private File plik;
    private YamlConfiguration dane;
    private NamespacedKey klucz;
    private NamespacedKey kluczKomendy;

    @Override
    public void onEnable() {
        klucz = new NamespacedKey(this, "voucher");
        kluczKomendy = new NamespacedKey(this, "komendy");
        getDataFolder().mkdirs();
        plik = new File(getDataFolder(), "vouchery.yml");
        dane = YamlConfiguration.loadConfiguration(plik);

        for (String nazwa : new String[]{"adodajvoucher", "dajvoucher", "usunvoucher", "customvoucher"}) {
            getCommand(nazwa).setExecutor(this);
            getCommand(nazwa).setTabCompleter(this);
        }
        Bukkit.getPluginManager().registerEvents(this, this);
    }

    // ---------------------------------------------------------------- komendy

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String nazwa = command.getName().toLowerCase();
        if (nazwa.equals("customvoucher")) {
            customVoucher(sender, args);
            return true;
        }
        if (args.length < 1) {
            msg(sender, "&cUzycie: " + uzycie(nazwa));
            if (!nazwa.equals("adodajvoucher")) {
                msg(sender, "&7Vouchery: &f" + String.join(", ", listaId()));
            }
            return true;
        }
        String id = args[0].toLowerCase();

        if (nazwa.equals("adodajvoucher")) {
            if (!(sender instanceof Player)) {
                msg(sender, "&cTej komendy mozna uzyc tylko w grze.");
            } else if (!id.matches("[a-z0-9_-]+")) {
                msg(sender, "&cID moze miec tylko litery bez polskich znakow, cyfry, _ i -");
            } else {
                wpisywanie.remove(((Player) sender).getUniqueId());
                otworzMenu((Player) sender, wczytajSzkic(id));
            }
            return true;
        }

        if (!listaId().contains(id)) {
            msg(sender, "&cNie ma vouchera o ID: " + id);
            return true;
        }

        if (nazwa.equals("usunvoucher")) {
            dane.set(id, null);
            msg(sender, zapiszPlik() ? "&aUsunieto voucher " + id : "&cBlad zapisu, sprawdz konsole.");
            return true;
        }

        // dajvoucher <id> [gracz] [ilosc]
        Player cel;
        if (args.length >= 2) {
            cel = Bukkit.getPlayerExact(args[1]);
        } else {
            cel = sender instanceof Player ? (Player) sender : null;
        }
        if (cel == null) {
            msg(sender, args.length >= 2 ? "&cTen gracz nie jest online." : "&cPodaj nick gracza.");
            return true;
        }
        int ilosc = 1;
        if (args.length >= 3) {
            try {
                ilosc = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                ilosc = 0;
            }
            if (ilosc < 1 || ilosc > 64) {
                msg(sender, "&cIlosc musi byc liczba od 1 do 64.");
                return true;
            }
        }
        ItemStack wzor = dane.getItemStack(id + ".item");
        if (wzor == null) {
            msg(sender, "&cPrzedmiot tego vouchera jest uszkodzony.");
            return true;
        }
        for (int i = 0; i < ilosc; i++) {
            daj(cel, oznacz(wzor, id));
        }
        msg(sender, "&aDano " + ilosc + "x voucher " + id + " graczowi " + cel.getName());
        return true;
    }

    /** /customvoucher <ranga> <czas>: kopiuje voucher z reki i podmienia {ranga} oraz {czas}. */
    private void customVoucher(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            msg(sender, "&cTej komendy mozna uzyc tylko w grze.");
            return;
        }
        Player p = (Player) sender;
        if (args.length != 2) {
            msg(p, "&cUzycie: /customvoucher <ranga> <czas>  &7np. /customvoucher vip 30d");
            return;
        }
        String ranga = args[0];
        String czas = args[1];
        if (!ranga.matches("[A-Za-z0-9_-]+")) {
            msg(p, "&cRanga moze miec tylko litery bez polskich znakow, cyfry, _ i -");
            return;
        }
        if (!czas.matches("\\d+[A-Za-z]+")) {
            msg(p, "&cCzas podaj np. 30d, 12h, 2w.");
            return;
        }
        ItemStack reka = p.getInventory().getItemInMainHand();
        String id = null;
        if (reka != null && reka.hasItemMeta()) {
            id = reka.getItemMeta().getPersistentDataContainer().get(klucz, PersistentDataType.STRING);
        }
        if (id == null || !dane.contains(id)) {
            msg(p, "&cTrzymaj w rece voucher, ktory ma byc wzorem.");
            return;
        }
        List<String> komendy = new ArrayList<>();
        boolean maZnacznik = false;
        for (String k : dane.getStringList(id + ".komendy")) {
            if (k.contains("<ranga>") || k.contains("<czas>")) {
                maZnacznik = true;
            }
            komendy.add(k.replace("<ranga>", ranga).replace("<czas>", czas));
        }
        if (komendy.isEmpty()) {
            msg(p, "&cTen voucher nie ma komend.");
            return;
        }
        ItemStack nowy = reka.clone();
        nowy.setAmount(1);
        ItemMeta meta = nowy.getItemMeta();
        if (meta.hasDisplayName()) {
            meta.setDisplayName(podmien(meta.getDisplayName(), ranga, czas));
        }
        if (meta.getLore() != null) {
            List<String> lore = new ArrayList<>();
            for (String l : meta.getLore()) {
                lore.add(podmien(l, ranga, czas));
            }
            meta.setLore(lore);
        }
        meta.getPersistentDataContainer().set(kluczKomendy, PersistentDataType.STRING, String.join("\n", komendy));
        nowy.setItemMeta(meta);
        daj(p, nowy);
        msg(p, "&aDostales voucher: ranga &f" + ranga + "&a na &f" + czas);
        if (!maZnacznik) {
            msg(p, "&eUwaga: komendy wzoru nie maja <ranga> ani <czas>, wiec nic sie nie zmienia. "
                    + "Edytuj wzor w /adodajvoucher " + id + ", np. lp user <gracz> parent addtemp <ranga> <czas>");
        }
    }

    /** Wstawia ranga/czas w miejsce {ranga} i {czas}; kolor bierze z tekstu wokol znacznika. */
    private static String podmien(String tekst, String ranga, String czas) {
        return tekst.replace("{ranga}", ranga.toUpperCase()).replace("{czas}", czas);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> wynik = new ArrayList<>();
            for (String id : listaId()) {
                if (id.startsWith(args[0].toLowerCase())) {
                    wynik.add(id);
                }
            }
            return wynik;
        }
        if (args.length == 2 && command.getName().equalsIgnoreCase("dajvoucher")) {
            return null; // null = podpowiada nicki graczy
        }
        return Collections.emptyList();
    }

    private String uzycie(String komenda) {
        if (komenda.equals("dajvoucher")) {
            return "/dajvoucher <id> [gracz] [ilosc]";
        }
        return "/" + komenda + " <id>";
    }

    // ---------------------------------------------------------------- kreator

    private Szkic wczytajSzkic(String id) {
        Szkic s = new Szkic(id);
        ItemStack zapisany = dane.getItemStack(id + ".item");
        if (zapisany != null) {
            s.item = zapisany.clone();
            s.komendy.addAll(dane.getStringList(id + ".komendy"));
        } else {
            s.item = przycisk(Material.PAPER, "&aVoucher " + id, "&7Kliknij prawym, aby uzyc");
        }
        return s;
    }

    private void otworzMenu(Player p, Szkic s) {
        s.menu = Bukkit.createInventory(s, 27, "Voucher: " + s.id);
        s.menu.setItem(PODGLAD, s.item.clone());
        s.menu.setItem(NAZWA, przycisk(Material.NAME_TAG, "&eZmien nazwe", "&7Kliknij i wpisz na czacie"));
        s.menu.setItem(LORE, przycisk(Material.WRITABLE_BOOK, "&eLore",
                "&7Lewy: dodaj linijke", "&7Prawy: wyczysc lore"));

        List<String> opis = new ArrayList<>();
        opis.add("&7Lewy: dodaj komende");
        opis.add("&7Prawy: usun wszystkie");
        for (String k : s.komendy) {
            opis.add("&f/" + k);
        }
        s.menu.setItem(KOMENDA, przycisk(Material.COMMAND_BLOCK, "&eKomendy",
                opis.toArray(new String[0])));
        s.menu.setItem(ZAPISZ, przycisk(Material.LIME_DYE, "&aZapisz i odbierz voucher"));
        s.menu.setItem(INFO, przycisk(Material.CHEST, "&bMasz gotowy przedmiot?",
                "&7Kliknij go w swoim ekwipunku,", "&7a stanie sie wygladem vouchera"));
        p.openInventory(s.menu);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Szkic)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player)) {
            return;
        }
        Player p = (Player) e.getWhoClicked();
        if (!p.hasPermission("vouchery.admin")) {
            return;
        }
        Szkic s = (Szkic) e.getInventory().getHolder();
        int slot = e.getRawSlot();

        // klikniecie w przedmiot we wlasnym ekwipunku = gotowy wyglad
        if (slot >= 27) {
            ItemStack wybrany = e.getCurrentItem();
            if (wybrany != null && wybrany.getType() != Material.AIR) {
                s.item = wybrany.clone();
                s.item.setAmount(1);
                pozniej(() -> otworzMenu(p, s));
            }
            return;
        }

        if (slot == NAZWA) {
            zapytaj(p, s, Pole.NAZWA, "&eWpisz nowa nazwe (kolory przez &, np. &6&lVIP)");
        } else if (slot == LORE) {
            if (e.isRightClick()) {
                ItemMeta meta = s.item.getItemMeta();
                meta.setLore(new ArrayList<>());
                s.item.setItemMeta(meta);
                pozniej(() -> otworzMenu(p, s));
            } else {
                zapytaj(p, s, Pole.LORE, "&eWpisz linijke lore (kolory przez &)");
            }
        } else if (slot == KOMENDA) {
            if (e.isRightClick()) {
                s.komendy.clear();
                pozniej(() -> otworzMenu(p, s));
            } else {
                zapytaj(p, s, Pole.KOMENDA,
                        "&eWpisz komende. <gracz> = nick uzywajacego, np. lp user <gracz> parent add vip");
            }
        } else if (slot == ZAPISZ) {
            zapisz(p, s);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Szkic) {
            e.setCancelled(true);
        }
    }

    private void zapytaj(Player p, Szkic s, Pole pole, String pytanie) {
        wpisywanie.put(p.getUniqueId(), new Wpisywanie(s, pole));
        pozniej(() -> {
            p.closeInventory();
            // pytanie bez zamiany kolorow, zeby znak & i przyklady byly widoczne
            p.sendMessage(ChatColor.YELLOW + pytanie.substring(2));
            msg(p, "&7Wpisz &canuluj&7, aby wrocic.");
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent e) {
        Wpisywanie w = wpisywanie.remove(e.getPlayer().getUniqueId());
        if (w == null) {
            return;
        }
        e.setCancelled(true);
        Player p = e.getPlayer();
        String tekst = e.getMessage().trim();
        // czat dziala w osobnym watku, wiec wracamy na glowny
        pozniej(() -> {
            if (!tekst.equalsIgnoreCase("anuluj")) {
                zastosuj(w, tekst);
            }
            otworzMenu(p, w.szkic);
        });
    }

    private void zastosuj(Wpisywanie w, String tekst) {
        if (w.pole == Pole.KOMENDA) {
            String komenda = tekst.startsWith("/") ? tekst.substring(1) : tekst;
            if (!komenda.isEmpty()) {
                w.szkic.komendy.add(komenda);
            }
            return;
        }
        ItemMeta meta = w.szkic.item.getItemMeta();
        if (w.pole == Pole.NAZWA) {
            meta.setDisplayName(kolor(tekst));
        } else {
            List<String> lore = meta.getLore() == null ? new ArrayList<>() : new ArrayList<>(meta.getLore());
            lore.add(kolor(tekst));
            meta.setLore(lore);
        }
        w.szkic.item.setItemMeta(meta);
    }

    private void zapisz(Player p, Szkic s) {
        if (s.komendy.isEmpty()) {
            msg(p, "&cNajpierw dodaj przynajmniej jedna komende.");
            return;
        }
        dane.set(s.id + ".item", s.item);
        dane.set(s.id + ".komendy", s.komendy);
        if (!zapiszPlik()) {
            msg(p, "&cBlad zapisu, sprawdz konsole.");
            return;
        }
        pozniej(() -> {
            p.closeInventory();
            daj(p, oznacz(s.item, s.id));
            msg(p, "&aZapisano voucher &f" + s.id + "&a. Kolejne: /dajvoucher " + s.id + " <gracz>");
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        wpisywanie.remove(e.getPlayer().getUniqueId());
    }

    // ---------------------------------------------------------------- uzycie vouchera

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack item = e.getItem();
        if (item == null || !item.hasItemMeta()) {
            return;
        }
        String id = item.getItemMeta().getPersistentDataContainer().get(klucz, PersistentDataType.STRING);
        if (id == null) {
            return;
        }
        e.setCancelled(true);
        Player p = e.getPlayer();
        String wlasne = item.getItemMeta().getPersistentDataContainer().get(kluczKomendy, PersistentDataType.STRING);
        List<String> komendy = wlasne != null ? Arrays.asList(wlasne.split("\n")) : dane.getStringList(id + ".komendy");
        if (komendy.isEmpty()) {
            msg(p, "&cTen voucher jest juz nieaktywny.");
            return;
        }

        // najpierw zabieramy voucher, potem komendy (ochrona przed podwojnym uzyciem)
        boolean lewaReka = e.getHand() == EquipmentSlot.OFF_HAND;
        ItemStack kopia = item.clone();
        ItemStack reszta = item.clone();
        reszta.setAmount(item.getAmount() - 1);
        if (reszta.getAmount() <= 0) {
            reszta = null;
        }
        if (lewaReka) {
            p.getInventory().setItemInOffHand(reszta);
        } else {
            p.getInventory().setItemInMainHand(reszta);
        }

        boolean udalo = false;
        for (String komenda : komendy) {
            String gotowa = komenda.replace("<gracz>", p.getName());
            if (Bukkit.dispatchCommand(Bukkit.getConsoleSender(), gotowa)) {
                udalo = true;
            } else {
                getLogger().warning("Voucher " + id + ": nie udalo sie wykonac komendy: " + gotowa);
            }
        }
        if (udalo) {
            msg(p, "&aUzyles vouchera!");
        } else {
            daj(p, oznacz(kopia, id));
            msg(p, "&cCos poszlo nie tak, voucher wrocil do ciebie. Zglos to administracji.");
        }
    }

    // ---------------------------------------------------------------- pomocnicze

    private ItemStack oznacz(ItemStack wzor, String id) {
        ItemStack item = wzor.clone();
        item.setAmount(1);
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(klucz, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    private void daj(Player p, ItemStack item) {
        for (ItemStack nadmiar : p.getInventory().addItem(item).values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), nadmiar);
        }
    }

    private ItemStack przycisk(Material material, String nazwa, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(kolor(nazwa));
        List<String> linie = new ArrayList<>();
        for (String l : Arrays.asList(lore)) {
            linie.add(kolor(l));
        }
        meta.setLore(linie);
        item.setItemMeta(meta);
        return item;
    }

    private List<String> listaId() {
        return new ArrayList<>(dane.getKeys(false));
    }

    private boolean zapiszPlik() {
        try {
            dane.save(plik);
            return true;
        } catch (IOException e) {
            getLogger().severe("Nie mozna zapisac vouchery.yml: " + e.getMessage());
            return false;
        }
    }

    private void pozniej(Runnable r) {
        Bukkit.getScheduler().runTask(this, r);
    }

    private static String kolor(String s) {
        return ChatColor.translateAlternateColorCodes('&', s);
    }

    private static void msg(CommandSender sender, String s) {
        sender.sendMessage(kolor(s));
    }
}
