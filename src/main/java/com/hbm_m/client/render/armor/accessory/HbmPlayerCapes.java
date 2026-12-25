package com.hbm_m.client.render.armor.accessory;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.hbm_m.client.render.armor.PlayerCapeProvider;
import com.hbm_m.main.MainRegistry;
import com.hbm_m.main.Polaroid;
import com.hbm_m.platform.RenderHooks;
import com.hbm_m.util.ShadyUtil;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * 1:1 port of 1.7.10 {@code RenderAccessoryUtility.getCloakFromPlayer} developer/contributor capes.
 * Uses pre-parsed {@link UUID}s (zero {@code UUID.toString()} allocation per frame).
 */
public final class HbmPlayerCapes implements PlayerCapeProvider {

    public static final HbmPlayerCapes INSTANCE = new HbmPlayerCapes();

    private static final UUID HB_MINECRAFT = UUID.fromString(ShadyUtil.HbMinecraft);
    private static final UUID SHIMMERING_BLAZE = UUID.fromString(ShadyUtil.ShimmeringBlaze);

    private static final ResourceLocation CAPE_HBM3 = cape("capehbm3");
    private static final ResourceLocation CAPE_HBM2 = cape("capehbm2");
    private static final ResourceLocation CAPE_BLAZE = cape("capeblaze");
    private static final ResourceLocation CAPE_BLAZE2 = cape("capeblaze2");
    private static final ResourceLocation CAPE_WIKI = cape("capewiki");
    private static final ResourceLocation CAPE_TEST = cape("capetest");

    private static final Map<UUID, ResourceLocation> STATIC_CAPES = new HashMap<>();
    private static final Set<UUID> CONTRIBUTOR_UUIDS = new HashSet<>();

    static {
        put(ShadyUtil.Drillgon, "capedrillgon");
        put(ShadyUtil.Dafnik, "capedafnik");
        put(ShadyUtil.LPkukin, "capeshield");
        put(ShadyUtil.LordVertice, "capevertice_2");
        put(ShadyUtil.Dr_Nostalgia, "capenostalgia2");
        put(ShadyUtil.Samino2, "capesam");
        put(ShadyUtil.Hoboy03new, "capehoboy_mk3");
        put(ShadyUtil.Dragon59MC, "capemaster");
        put(ShadyUtil.Steelcourage, "capemek");
        put(ShadyUtil.ZippySqrl, "capezippysqrl");
        put(ShadyUtil.Schrabby, "capeschrabbyalt");
        put(ShadyUtil.SweatySwiggs, "capesweatyswiggs");
        put(ShadyUtil.Doctor17, "capedoctor17");
        put(ShadyUtil.Doctor17PH, "capedoctor17");
        put(ShadyUtil.FifeMiner, "capeleftnugget");
        put(ShadyUtil.lag_add, "caperightnugget");
        put(ShadyUtil.Tankish, "capetankish");
        put(ShadyUtil.FrizzleFrazzle, "capefrizzlefrazzle");
        put(ShadyUtil.Ma118, "capevaer");
        put(ShadyUtil.Adam29Adam29, "capeadam");
        put(ShadyUtil.Alcater, "capealcater");
        put(ShadyUtil.ege444, "capejame");

        for (String uuidStr : ShadyUtil.contributors) {
            CONTRIBUTOR_UUIDS.add(UUID.fromString(uuidStr));
        }
    }

    private HbmPlayerCapes() {}

    private static ResourceLocation cape(String name) {
        return ResourceLocation.fromNamespaceAndPath(MainRegistry.MOD_ID, "textures/models/capes/" + name + ".png");
    }

    private static void put(String uuidStr, String capeName) {
        STATIC_CAPES.put(UUID.fromString(uuidStr), cape(capeName));
    }

    @Override
    @Nullable
    public ResourceLocation getCape(Player player) {
        UUID uuid = player.getUUID();
        if (HB_MINECRAFT.equals(uuid)) {
            return Polaroid.id() == 11 ? CAPE_HBM2 : CAPE_HBM3;
        }
        if (SHIMMERING_BLAZE.equals(uuid)) {
            return Polaroid.id() == 11 ? CAPE_BLAZE2 : CAPE_BLAZE;
        }
        ResourceLocation staticCape = STATIC_CAPES.get(uuid);
        if (staticCape != null) {
            return staticCape;
        }
        if (CONTRIBUTOR_UUIDS.contains(uuid)) {
            return CAPE_WIKI;
        }
        String name = RenderHooks.getPlayerProfileName(player);
        if (name != null && name.startsWith("Player")) {
            return CAPE_TEST;
        }
        return null;
    }
}
