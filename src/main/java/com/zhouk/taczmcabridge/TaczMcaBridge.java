package com.zhouk.taczmcabridge;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * TACZ 与凡家物语联动。
 *
 * <p>让凡家物语里「弓箭手」职业的村民在手里拿着 TACZ 的枪时真的会开枪。
 * 守卫维持近战，不做改动。
 */
@Mod(TaczMcaBridge.MOD_ID)
public final class TaczMcaBridge {
    public static final String MOD_ID = "tacz_mca_bridge";

    public TaczMcaBridge(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(ArcherGunTicker::onEntityTick);
    }
}
