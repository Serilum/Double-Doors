package com.serilum.doubledoors.events;

import com.natamus.collective.functions.BlockFunctions;
import com.serilum.doubledoors.config.ConfigHandler;
import com.serilum.doubledoors.util.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.HashMap;

public class DoorEvent {
	private static final HashMap<BlockPos, BlockPos> openedDoorPosBySwitchPos = new HashMap<>();
	
	public static void onNeighbourNotice(Level level, BlockPos blockPos, BlockState blockState, EnumSet<Direction> notifiedSides, boolean forceRedstoneUpdate) {
		if (level.isClientSide) {
			return;
		}

		if (!ConfigHandler.enableRedstoneOpening) {
			return;
		}

		if (!Util.isRedstoneSwitch(blockState)) {
			return;
		}

		if (!Util.isSwitchOn(blockState)) {
			BlockPos openedDoorPos = openedDoorPosBySwitchPos.remove(blockPos);
			if (openedDoorPos == null) {
				return;
			}

			BlockState openedDoorState = level.getBlockState(openedDoorPos);
			if (Util.isDoorBlock(level, openedDoorState)) {
				Util.processDoor(null, level, openedDoorPos, openedDoorState, false);
			}
			return;
		}

		if (openedDoorPosBySwitchPos.containsKey(blockPos)) {
			return;
		}

		BlockPos doorPos = Util.findDoorPoweredBySwitch(level, blockPos);
		if (doorPos == null) {
			return;
		}

		if (Util.processDoor(null, level, doorPos, level.getBlockState(doorPos), true)) {
			openedDoorPosBySwitchPos.put(blockPos.immutable(), doorPos);
		}
	}

	public static void onDoorClick(Level level, @Nullable Player player, InteractionHand interactionHand, BlockPos blockPos, BlockHitResult blockHitResult) {
		if (!interactionHand.equals(InteractionHand.MAIN_HAND)) {
			return;
		}

		if (player != null) {
			if (player.isCrouching()) {
				return;
			}
		}

		BlockState clickState = level.getBlockState(blockPos);

		if (!Util.isDoorBlock(level, clickState)) {
			return;
		}

		if (!BlockFunctions.canOpenByHand(clickState)) {
			return;
		}

		Util.processDoor(player, level, blockPos, clickState, null);
	}
}
