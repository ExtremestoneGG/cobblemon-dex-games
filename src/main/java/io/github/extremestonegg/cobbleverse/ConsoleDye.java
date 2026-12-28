package io.github.extremestonegg.cobbleverse;

import net.minecraft.item.DyeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.*;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.world.World;

/** One device and one dye, in any two slots. Renames and custom data survive. */
final class ConsoleDye extends SpecialCraftingRecipe {
    static final RecipeSerializer<ConsoleDye> SERIALIZER=new SpecialRecipeSerializer<>(ConsoleDye::new);
    ConsoleDye(CraftingRecipeCategory category){super(category);}
    private static ItemStack mix(CraftingRecipeInput input){
        if(input.getStackCount()!=2)return ItemStack.EMPTY;
        ItemStack device=ItemStack.EMPTY;
        DyeItem dye=null;
        for(ItemStack s:input.getStacks()){
            if(s.isEmpty())continue;
            if(s.isOf(Dexboy.ITEM)||Dexboy.dual(s))device=s;
            else if(s.getItem() instanceof DyeItem d)dye=d;
            else return ItemStack.EMPTY;
        }
        if(device.isEmpty()||dye==null)return ItemStack.EMPTY;
        ItemStack output=Dexboy.painted(device,dye.getColor());
        return Dexboy.caseColor(device)==Dexboy.caseColor(output)?ItemStack.EMPTY:output;
    }
    @Override public boolean matches(CraftingRecipeInput input,World world){return !mix(input).isEmpty();}
    @Override public ItemStack craft(CraftingRecipeInput input,RegistryWrapper.WrapperLookup lookup){return mix(input);}
    @Override public boolean fits(int width,int height){return width*height>=2;}
    @Override public RecipeSerializer<?> getSerializer(){return SERIALIZER;}
}
