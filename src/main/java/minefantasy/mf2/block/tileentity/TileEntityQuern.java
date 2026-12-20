package minefantasy.mf2.block.tileentity;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import minefantasy.mf2.api.crafting.MFRecipeKeys;
import minefantasy.mf2.api.crafting.MFRecipes;
import minefantasy.mf2.api.crafting.Requirements;
import minefantasy.mf2.api.recipe.CheckResult;
import minefantasy.mf2.api.recipe.CraftInventory;
import minefantasy.mf2.api.recipe.CraftPlan;
import minefantasy.mf2.api.recipe.Diagnosis;
import minefantasy.mf2.api.recipe.Input;
import minefantasy.mf2.api.recipe.ProcessRecipe;
import minefantasy.mf2.api.recipe.RecipeEntry;
import minefantasy.mf2.item.list.ComponentListMF;

public class TileEntityQuern extends TileEntityContainerStation implements Diagnosis.Source {

    public TileEntityQuern() {
        super(1);
    }

    public int turnAngle;
    private ItemStack[] inv = new ItemStack[3]; // 0 input, 1 pot, 2 output
    private int postUseTicks;
    private static final int DRIVE_TICKS = 10;
    private static final int QUARTER = getMaxRevs() / 4;
    private final CraftState grind = new CraftState();
    private boolean paying;

    public static final int getMaxRevs() {
        return 100;
    }

    public static boolean isInput(ItemStack input) {
        return MFRecipes.accepts(MFRecipes.QUERN, input);
    }

    /**
     * The grind the current contents allow: one input (and the pot, if the recipe uses it up) into the output slot.
     */
    public CheckResult check() {
        if (inv[0] == null || isReturned(0, inv[0])) return CheckResult.failure(CheckResult.Reason.MISSING_INPUT);
        RecipeEntry<ProcessRecipe> entry = MFRecipes
                .find(MFRecipes.QUERN, inv[0], recipe -> stationProblem(recipe) == null);
        return entry == null ? CheckResult.failure(CheckResult.Reason.NO_RECIPE) : checkOutput(entry);
    }

    private CheckResult.Reason stationProblem(ProcessRecipe recipe) {
        if (recipe.get(MFRecipeKeys.CONSUME_POT, true) && !isPot(inv[1])) return CheckResult.Reason.of("pot");
        return Requirements.QUERN.stationProblem(getTier(), recipe.get(MFRecipeKeys.TIER, 0));
    }

    private CheckResult checkOutput(RecipeEntry<ProcessRecipe> entry) {
        CraftPlan.Builder plan = processPlan(MFRecipes.QUERN, entry, 0, 2);
        if (entry.getRecipe().get(MFRecipeKeys.CONSUME_POT, true)) {
            plan.use(1, Input.of(inv[1]).amount(1), inv[1]);
        }
        CraftPlan built = plan.build();
        return built.canApplySpilling(CraftInventory.of(this)) ? CheckResult.success(built)
                : CheckResult.failure(CheckResult.Reason.OUTPUT_FULL);
    }

    /** Every recipe the input could use, in lookup order, and why each is or is not the grind. */
    @Override
    public Diagnosis diagnose(EntityPlayer player) {
        ItemStack input = inv[0];
        if (input == null || isReturned(0, input)) {
            return Diagnosis.problem("quern", CheckResult.Reason.MISSING_INPUT);
        }
        return Diagnosis.of(
                "quern",
                Diagnosis.walk(
                        MFRecipes.QUERN.published().candidates(Input.lookupKeys(input)),
                        recipe -> true,
                        entry -> {
                            ProcessRecipe recipe = entry.getRecipe();
                            CheckResult.Reason reason = recipe.getInput().explain(input);
                            return reason == null ? stationProblem(recipe) : reason;
                        },
                        entry -> checkOutput(entry).getReason()).getCandidates());
    }

    public static boolean isPot(ItemStack item) {
        return item != null && item.getItem() == ComponentListMF.clay_pot
                && item.stackSize > 0
                && item.stackSize <= item.getMaxStackSize();
    }

    /** The same valid grind as check(), with an explanation when a pot or station tier prevents it. */
    public CheckResult inspectWork() {
        if (inv[0] == null) return CheckResult.failure(CheckResult.Reason.MISSING_INPUT);
        CheckResult result = check();
        if (result.isSuccess() || result.getReason() != CheckResult.Reason.NO_RECIPE) return result;
        RecipeEntry<ProcessRecipe> entry = MFRecipes.find(MFRecipes.QUERN, inv[0]);
        if (entry == null) return result;
        CheckResult.Reason problem = stationProblem(entry.getRecipe());
        return problem == null ? result : CheckResult.failure(problem);
    }

    private boolean atRestPosition() {
        return turnAngle % QUARTER == 0;
    }

    @Override
    public void updateEntity() {
        super.updateEntity();
        if (postUseTicks == 0 && atRestPosition()) return;
        if (postUseTicks > 0) postUseTicks--;
        if (postUseTicks > 0 || !atRestPosition()) {
            turnAngle = (turnAngle + 1) % getMaxRevs();
            if (!worldObj.isRemote && atRestPosition()) {
                playTurn();
                complete(true);
                if (postUseTicks > 1) grind.follow(check().getPlan());
            }
        }
        if (!worldObj.isRemote) saveLater();
    }

    private void playTurn() {
        worldObj.playSoundEffect(xCoord, yCoord, zCoord, "minefantasy2:block.quern", 1.0F, 1.0F);
    }

    public boolean onUse(EntityPlayer user) {
        if (!canWorkHere(user) || paying) return false;
        boolean starting = atRestPosition() && postUseTicks <= 1;
        if (!worldObj.isRemote && starting) {
            grind.follow(check().getPlan());
            if (turnAngle == 0) playTurn();
        }
        postUseTicks = DRIVE_TICKS;
        if (!worldObj.isRemote) {
            saveLater();
            sendState(starting);
        }
        return true;
    }

    public int getPostUseTicks() {
        return postUseTicks;
    }

    public void setPostUseTicks(int postUseTicks) {
        this.postUseTicks = Math.max(0, Math.min(DRIVE_TICKS, postUseTicks));
    }

    /** Direct machine use is one complete grind. A moving wheel owes its original quarter-turn recipe. */
    public boolean onRevolutionComplete() {
        return complete(!atRestPosition() || postUseTicks > 0);
    }

    private boolean complete(boolean bound) {
        if (paying) return false;
        CheckResult result = check();
        if (worldObj.isRemote) return result.isSuccess();
        if (bound) {
            boolean matches = grind.holds(result.getPlan());
            grind.follow(null);
            saveLater();
            if (!matches) return false;
        }
        if (!result.isSuccess()) return false;
        paying = true;
        try {
            if (!applyWithReturns(result.getPlan())) return false;
            worldObj.playSoundEffect(xCoord, yCoord, zCoord, "minefantasy2:block.craftprimitive", 0.5F, 1.2F);
            return true;
        } finally {
            paying = false;
        }
    }

    private int getTier() {
        return 0;
    }

    @Override
    public String getInventoryName() {
        return "gui.quern.name";
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack item) {
        return slot == 0 ? !isReturned(0, inv[0]) && isInput(item) : slot == 1 && isPot(item);
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        inv = InventorySlots.read(nbt, "Items", inv.length);
        readReturns(nbt, inv);
        show(nbt);
        grind.read(nbt.getCompoundTag("Grind"));
    }

    @Override
    public void writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);

        InventorySlots.write(nbt, "Items", inv);
        writeReturns(nbt, inv);
        writeMotion(nbt);
        NBTTagCompound saved = new NBTTagCompound();
        grind.write(saved);
        nbt.setTag("Grind", saved);
    }

    @SideOnly(Side.CLIENT)
    public String getTextureName() {
        return "quern_basic";
    }

    @Override
    protected ItemStack[] slots() {
        return inv;
    }

    @Override
    protected NBTTagCompound describe() {
        NBTTagCompound state = new NBTTagCompound();
        writeMotion(state);
        return state;
    }

    private void writeMotion(NBTTagCompound state) {
        state.setInteger("TurnAngle", turnAngle);
        state.setInteger("PostUseTicks", postUseTicks);
    }

    @Override
    public void show(NBTTagCompound state) {
        int angle = state.getInteger("TurnAngle");
        turnAngle = angle >= 0 && angle < getMaxRevs() ? angle : 0;
        setPostUseTicks(state.getInteger("PostUseTicks"));
    }

    @Override
    public Role role(int slot) {
        return slot == 2 ? Role.OUTPUT : Role.INPUT;
    }
}
