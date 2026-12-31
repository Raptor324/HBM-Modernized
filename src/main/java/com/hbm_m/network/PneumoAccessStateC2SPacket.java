package com.hbm_m.network;

import com.hbm_m.inventory.menu.PneumoStorageAccessMenu;

import dev.architectury.networking.NetworkManager.PacketContext;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;

/**
 * Display state of the access terminal: page offset, search text, sort mode, and detailed search.
 *
 * <p>In the original both sides share the same container, and the screen pushes the page offset
 * across via a click on the special slot {@code -666}. In 1.20 the server builds the display window
 * alone, so the entire state travels as a dedicated packet here - otherwise search and sorting would
 * remain purely visual with no effect.</p>
 */
public class PneumoAccessStateC2SPacket implements C2SPacket {

    private static final int MAX_SEARCH_LENGTH = 50;

    private final int listingStart;
    private final String search;
    private final int sorting;
    private final boolean detailedSearch;

    private PneumoAccessStateC2SPacket(int listingStart, String search, int sorting, boolean detailedSearch) {
        this.listingStart = listingStart;
        this.search = search;
        this.sorting = sorting;
        this.detailedSearch = detailedSearch;
    }

    public static PneumoAccessStateC2SPacket decode(FriendlyByteBuf buf) {
        return new PneumoAccessStateC2SPacket(buf.readInt(), buf.readUtf(MAX_SEARCH_LENGTH),
                buf.readInt(), buf.readBoolean());
    }

    @Override
    public void write(FriendlyByteBuf buf) {
        buf.writeInt(listingStart);
        buf.writeUtf(search, MAX_SEARCH_LENGTH);
        buf.writeInt(sorting);
        buf.writeBoolean(detailedSearch);
    }

    public static void handle(PneumoAccessStateC2SPacket msg, PacketContext context) {
        context.queue(() -> {
            if (!(context.getPlayer() instanceof ServerPlayer player)) return;
            if (!(player.containerMenu instanceof PneumoStorageAccessMenu menu)) return;

            menu.setSorting(msg.sorting);
            menu.setDetailedSearch(msg.detailedSearch);
            menu.setSearchString(msg.search);
            // Last, because the three before reset the display to the beginning.
            menu.setListingStart(msg.listingStart);
        });
    }

    public static void send(int listingStart, String search, int sorting, boolean detailedSearch) {
        String trimmed = search.length() > MAX_SEARCH_LENGTH ? search.substring(0, MAX_SEARCH_LENGTH) : search;
        ModPacketHandler.sendToServer(ModPacketHandler.PNEUMO_ACCESS_STATE,
                new PneumoAccessStateC2SPacket(listingStart, trimmed, sorting, detailedSearch));
    }
}
