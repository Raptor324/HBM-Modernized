package com.hbm_m.blockentity.network.radio;

import com.hbm_m.block.machines.radio.RadioTorchBaseBlock;
import com.hbm_m.blockentity.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Port of {@code TileEntityRadioTorchReceiver} (1.7.10 Original). Listens on {@link #channel} and
 * outputs the received value as a redstone signal via {@link #lastState}.
 * <p>
 * <p><b>One word blows it up.</b> If the message {@code selfdestruct} arrives on the channel,
 * the receiver explodes. This is intentional in the original: anyone who knows the radio channel of
 * another player's facility can knock it out - so choose your channels carefully.</p>
 */
public class RadioTorchReceiverBlockEntity extends RadioTorchBaseBlockEntity {

    public RadioTorchReceiverBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.RADIO_TORCH_RECEIVER_BE.get(), pos, state);
    }

    public static void tick(Level level, BlockPos pos, BlockState state, RadioTorchReceiverBlockEntity be) {
        if (level.isClientSide) return;
        RTTYNetwork.tickIfNeeded(level.getGameTime());
        if (be.channel.isEmpty()) return;

        RTTYNetwork.RttyChannel chan = RTTYNetwork.listen(level, be.channel);
        if (chan == null) return;
        if (!(be.polling || (chan.timeStamp > be.lastUpdate - 1 && chan.timeStamp != -1))) return;

        String msg = String.valueOf(chan.signal);
        be.lastUpdate = level.getGameTime();

        // 1:1 port: the special command detonates the receiver. Anyone who knows the channel can
        // disable another player's facility with it - that is the whole point in the original.
        if ("selfdestruct".equals(msg)) {
            RTTYNetwork.selfDestruct(level, pos);
            return;
        }

        int nextState = 0;

        if (be.customMap) {
            for (int i = 15; i >= 0; i--) {
                if (msg.equals(be.mapping[i])) {
                    nextState = i;
                    break;
                }
            }
        } else {
            int sig;
            try {
                sig = Integer.parseInt(msg);
            } catch (NumberFormatException x) {
                sig = 0;
            }
            nextState = Math.max(0, Math.min(15, sig));
        }

        if (chan.timeStamp < be.lastUpdate - 2 && be.polling) nextState = 0;

        if (be.lastState != nextState) {
            be.lastState = nextState;
            be.setChanged();
            be.syncToClient();
            level.updateNeighborsAt(pos, state.getBlock());
            boolean lit = nextState > 0;
            if (state.hasProperty(RadioTorchBaseBlock.LIT) && state.getValue(RadioTorchBaseBlock.LIT) != lit) {
                level.setBlock(pos, state.setValue(RadioTorchBaseBlock.LIT, lit), 3);
            }
        }
    }
}
