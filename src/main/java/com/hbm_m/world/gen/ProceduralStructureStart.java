package com.hbm_m.world.gen;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import com.hbm_m.world.gen.component.Component;

import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;

/**
 * 1:1 {@code com.hbm.world.gen.ProceduralStructureStart}: builds piece-based structures from weighted pieces
 * ({@link Weight}) starting from a starter piece, with size and distance limits. Port: instead of
 * {@code StructureStart}, produces a list of pieces for {@link com.hbm_m.world.gen.nbt.NBTStructureGen}.
 */
public class ProceduralStructureStart {

    /** All pieces of the structure (original {@code components}). */
    public final List<StructurePiece> components = new ArrayList<>();
    /** Queue of pieces whose {@code buildComponent} is still called in random order. */
    public List<StructurePiece> queuedComponents = new ArrayList<>();
    /** Weights for this structure - exhausted weights are removed. */
    protected List<Weight> componentWeightList;

    protected final int chunkX;
    protected final int chunkZ;

    public ProceduralStructureStart(int chunkX, int chunkZ) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
    }

    /** 'starter' is the initial piece (like the village well). */
    public ProceduralStructureStart buildStart(Random rand, StructurePiece starter, Weight... weights) {
        prepareWeights(weights);

        components.add(starter);
        queuedComponents.add(starter);
        while (!queuedComponents.isEmpty()) {
            final int i = rand.nextInt(queuedComponents.size());
            StructurePiece component = queuedComponents.remove(i);
            if (component instanceof ProceduralComponent proc)
                proc.buildComponent(this, rand); // additional pieces are appended to the list
        }

        return this;
    }

    public void prepareWeights(Weight... weights) {
        componentWeightList = new ArrayList<>(weights.length);

        for (int i = 0; i < weights.length; i++) {
            weights[i].instancesSpawned = 0;
            componentWeightList.add(weights[i]);
        }
    }

    protected int getTotalWeight() {
        boolean flag = false;
        int totalWeight = 0;
        Weight weight;

        for (Iterator<Weight> iterator = componentWeightList.iterator(); iterator.hasNext(); totalWeight += weight.weight) { // entire list for total weight
            weight = iterator.next();

            if (weight.instanceLimit >= 0 && weight.instancesSpawned < weight.instanceLimit) // can any more pieces still be added?
                flag = true;
        }

        return flag ? totalWeight : -1;
    }

    protected StructurePiece getWeightedComponent(StructurePiece last, Random rand, int minX, int minY, int minZ, int coordMode, int componentType) {
        int totalWeight = getTotalWeight();

        if (totalWeight < 0)
            return null;

        for (int i = 0; i < 5; i++) {
            int value = rand.nextInt(totalWeight); // random value based on piece count
            Iterator<Weight> iterator = componentWeightList.iterator();

            while (iterator.hasNext()) {
                Weight weight = iterator.next();
                value -= weight.weight; // until the value drops below 0

                if (value < 0) {
                    if (!weight.canSpawnStructure(componentType, coordMode, last)) // additional state check? restart from beginning
                        break;

                    StructurePiece component = weight.lambda.findValidPlacement(components, rand, minX, minY, minZ, coordMode, componentType); // gewaehltes Bauteil bauen

                    if (component != null) { // built: add it
                        weight.instancesSpawned++;

                        if (!weight.canSpawnMoreStructures()) // can never appear again? remove from selection
                            componentWeightList.remove(weight);

                        return component;
                    }

                }
            }
        }

        return null;
    }

    protected int sizeLimit = 50;
    protected int distanceLimit = 64;

    /** Next valid piece within the bounds of this start. */
    protected StructurePiece getNextValidComponent(StructurePiece last, Random rand, int minX, int minY, int minZ, int coordMode, int componentType) {

        if (components.size() > sizeLimit) // hard limit on piece count
            return null;

        if (Math.abs(minX - (chunkX * 16 + 8)) <= distanceLimit && Math.abs(minZ - (chunkZ * 16 + 8)) <= distanceLimit) { // hard limit on bounding extent

            StructurePiece structure = getWeightedComponent(last, rand, minX, minY, minZ, coordMode, componentType + 1); // null if everything fails

            if (structure != null) {
                this.components.add(structure);
                this.queuedComponents.add(structure);
            }

            return structure;
        }

        return null;
    }

    /** Bounding box of all components (original {@code StructureStart.boundingBox}). */
    public BoundingBox getBoundingBox() {
        BoundingBox box = null;
        for (StructurePiece piece : components) {
            box = box == null ? piece.getBoundingBox() : BoundingBox.encapsulatingBoxes(List.of(box, piece.getBoundingBox())).orElse(box);
        }
        return box;
    }

    /** 1.7.10 {@code StructureStart.markAvailableHeight}: lower structure below sea level. */
    public void markAvailableHeight(Random rand, int offset) {
        BoundingBox box = getBoundingBox();
        int i = 63 - offset;
        int j = box.getYSpan() + 1;

        if (j < i) {
            j += rand.nextInt(i - j);
        }

        int k = j - box.maxY();

        for (StructurePiece component : components) {
            component.move(0, k, 0);
        }
    }

    /**
     * Sets the bounding box of the next piece from anchor, offset, and dimensions. Offsets always shift the
     * anchor toward +x, +y, +z (relative to South); dimensions are the actual sizes.
     */
    public static BoundingBox getComponentToAddBoundingBox(int posX, int posY, int posZ, int offsetX, int offsetY, int offsetZ, int maxX, int maxY, int maxZ, int coordMode) {
        switch (coordMode) {
            default:
            case 0: return new BoundingBox(posX + offsetX, posY + offsetY, posZ + offsetZ, posX + maxX - 1 + offsetX, posY + maxY - 1 + offsetY, posZ + maxZ - 1 + offsetZ); // Sued
            case 1: return new BoundingBox(posX - maxZ + 1 - offsetZ, posY + offsetY, posZ + offsetX, posX - offsetZ, posY + maxY - 1 + offsetY, posZ + maxX - 1 + offsetX); // West
            case 2: return new BoundingBox(posX - maxX + 1 - offsetX, posY + offsetY, posZ - maxZ + 1 - offsetZ, posX - offsetX, posY + maxY - 1 + offsetY, posZ + offsetZ); // Nord
            case 3: return new BoundingBox(posX + offsetZ, posY + offsetY, posZ - maxX + 1 - offsetX, posX + maxZ - 1 + offsetZ, posY + maxY - 1 + offsetY, posZ - offsetX); // Ost
        }
    }

    /** Component with child components. */
    public interface ProceduralComponent {

        default void buildComponent(ProceduralStructureStart start, Random rand) { }

        private static int type(StructurePiece caller) {
            return caller instanceof Component c ? c.getComponentType() : caller.getGenDepth();
        }

        /** Next component in facing direction; +1 on the minZ anchor (relative to south). */
        default StructurePiece getNextComponentNormal(ProceduralStructureStart start, StructurePiece caller, int coordMode, Random rand, int offset, int offsetY) {
            BoundingBox box = caller.getBoundingBox();
            switch (coordMode) {
                case 0: return start.getNextValidComponent(caller, rand, box.minX() + offset, box.minY() + offsetY, box.maxZ() + 1, coordMode, type(caller)); // Sued
                case 1: return start.getNextValidComponent(caller, rand, box.minX() - 1, box.minY() + offsetY, box.minZ() + offset, coordMode, type(caller)); // West
                case 2: return start.getNextValidComponent(caller, rand, box.maxX() - offset, box.minY() + offsetY, box.minZ() - 1, coordMode, type(caller)); // Nord
                case 3: return start.getNextValidComponent(caller, rand, box.maxX() + 1, box.minY() + offsetY, box.maxZ() - offset, coordMode, type(caller)); // Ost
                default: return null;
            }
        }

        /** Next component opposite to the facing direction. */
        default StructurePiece getNextComponentAntiNormal(ProceduralStructureStart start, StructurePiece caller, int coordMode, Random rand, int offset, int offsetY) {
            BoundingBox box = caller.getBoundingBox();
            switch (coordMode) {
                case 0: return start.getNextValidComponent(caller, rand, box.maxX() - offset, box.minY() + offsetY, box.minZ() - 1, 2, type(caller)); // Sued
                case 1: return start.getNextValidComponent(caller, rand, box.maxX() + 1, box.minY() + offsetY, box.maxZ() - offset, 3, type(caller)); // West
                case 2: return start.getNextValidComponent(caller, rand, box.minX() + offset, box.minY() + offsetY, box.maxZ() + 1, 0, type(caller)); // Nord
                case 3: return start.getNextValidComponent(caller, rand, box.minX() - 1, box.minY() + offsetY, box.minZ() + offset, 1, type(caller)); // Ost
                default: return null;
            }
        }

        /** Next component to the west (-X) relative to this component. */
        default StructurePiece getNextComponentWest(ProceduralStructureStart start, StructurePiece caller, int coordMode, Random rand, int offset, int offsetY) {
            BoundingBox box = caller.getBoundingBox();
            switch (coordMode) {
                case 0: return start.getNextValidComponent(caller, rand, box.minX() - 1, box.minY() + offsetY, box.minZ() + offset, 1, type(caller)); // Sued
                case 1: return start.getNextValidComponent(caller, rand, box.maxX() - offset, box.minY() + offsetY, box.minZ() - 1, 2, type(caller)); // West
                case 2: return start.getNextValidComponent(caller, rand, box.maxX() + 1, box.minY() + offsetY, box.maxZ() - offset, 3, type(caller)); // Nord
                case 3: return start.getNextValidComponent(caller, rand, box.minX() + offset, box.minY() + offsetY, box.maxZ() + 1, 0, type(caller)); // Ost
                default: return null;
            }
        }

        /** Next component to the east (+X) relative to this component. */
        default StructurePiece getNextComponentEast(ProceduralStructureStart start, StructurePiece caller, int coordMode, Random rand, int offset, int offsetY) {
            BoundingBox box = caller.getBoundingBox();
            switch (coordMode) {
                case 0: return start.getNextValidComponent(caller, rand, box.maxX() + 1, box.minY() + offsetY, box.maxZ() - offset, 3, type(caller)); // Sued
                case 1: return start.getNextValidComponent(caller, rand, box.minX() + offset, box.minY() + offsetY, box.maxZ() + 1, 0, type(caller)); // West
                case 2: return start.getNextValidComponent(caller, rand, box.minX() - 1, box.minY() + offsetY, box.minZ() + offset, 1, type(caller)); // Nord
                case 3: return start.getNextValidComponent(caller, rand, box.maxX() - offset, box.minY() + offsetY, box.minZ() - 1, 2, type(caller)); // Ost
                default: return null;
            }
        }
    }

    /** Returns a new instance of the component or null if it does not fit (bounding-box check). */
    @FunctionalInterface
    public interface InstantiateStructure {
        StructurePiece findValidPlacement(List<StructurePiece> components, Random rand, int minX, int minY, int minZ, int coordMode, int componentType);
    }

    public static class Weight {

        public final InstantiateStructure lambda; // see above

        public final int weight; // weight of this component
        public int instancesSpawned; // how many have already spawned
        public int instanceLimit; // Hoechstzahl: -1 = unbegrenzt

        public Weight(int weight, int limit, InstantiateStructure lambda) {
            this.weight = weight;
            this.instanceLimit = limit;
            this.lambda = lambda;
        }

        // can another piece still spawn based on the input data?
        public boolean canSpawnStructure(int componentAmount, int coordMode, StructurePiece component) {
            return this.instanceLimit < 0 || this.instancesSpawned < this.instanceLimit;
        }

        // can any piece still spawn at all? (otherwise remove from the list)
        public boolean canSpawnMoreStructures() {
            return this.instanceLimit < 0 || this.instancesSpawned < this.instanceLimit;
        }
    }
}
