package com.serilum.doubledoors.events;

import com.serilum.collective.functions.BlockFunctions;
import com.serilum.doubledoors.config.ConfigHandler;
import com.serilum.doubledoors.util.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

import org.jetbrains.annotations.Nullable;

public class DoorEvent {
	public static void onNeighborChanged(Level level, BlockPos blockPos, BlockState previousBlockState) {
		if (level.isClientSide()) {
			return;
		}

		if (!ConfigHandler.enableRedstoneOpening) {
			return;
		}

		if (!Util.isDoorBlock(previousBlockState) || !previousBlockState.hasProperty(BlockStateProperties.OPEN)) {
			return;
		}

		BlockState blockState = level.getBlockState(blockPos);
		if (!blockState.is(previousBlockState.getBlock())) {
			return;
		}

		boolean isOpen = blockState.getValue(BlockStateProperties.OPEN);
		if (isOpen == previousBlockState.getValue(BlockStateProperties.OPEN)) {
			return;
		}

		if (isOpen && !ConfigHandler.enableIndirectRedstoneOpening && !Util.isDoorNextToActiveSwitch(level, blockPos, blockState)) {
			return;
		}

		Util.processDoor(null, level, blockPos, blockState, isOpen);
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

		if (!Util.isDoorBlock(clickState)) {
			return;
		}

		if (!BlockFunctions.canOpenByHand(clickState)) {
			return;
		}

		Util.processDoor(player, level, blockPos, clickState, null);
	}
}
