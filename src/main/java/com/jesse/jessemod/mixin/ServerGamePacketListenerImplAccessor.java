package com.jesse.jessemod.mixin;

import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Lets Levitate reset the anti-fly counter; otherwise a dedicated server with
 * allow-flight=false kicks hovering players after ~4 seconds.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public interface ServerGamePacketListenerImplAccessor {
	@Accessor("aboveGroundTickCount")
	void jessemod$setAboveGroundTickCount(int ticks);
}
