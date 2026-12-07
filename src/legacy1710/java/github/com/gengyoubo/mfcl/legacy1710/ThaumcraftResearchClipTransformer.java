package github.com.gengyoubo.mfcl.legacy1710;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Marks the TC4 research-node pass and skips links to missing research. */
public final class ThaumcraftResearchClipTransformer implements IClassTransformer {
    private static final String CATEGORIES = "thaumcraft/api/research/ResearchCategories";
    private static final String RESEARCH = "thaumcraft/api/research/ResearchItem";

    @Override public byte[] transform(String name,String transformedName,byte[] bytes) {
        if(bytes==null||!"thaumcraft.client.gui.GuiResearchBrowser".equals(name))return bytes;
        ClassNode node=new ClassNode();new ClassReader(bytes).accept(node,0);
        boolean found=false;
        for(MethodNode method:node.methods) {
            if(!method.name.equals("genResearchBackground")||!method.desc.equals("(IIF)V"))continue;
            FieldInsnNode start=null,end=null;
            for(AbstractInsnNode instruction:method.instructions.toArray())if(instruction instanceof FieldInsnNode) {
                FieldInsnNode field=(FieldInsnNode)instruction;
                if(start==null&&field.getOpcode()==Opcodes.PUTFIELD&&field.name.equals("currentHighlight")&&field.desc.equals("Lthaumcraft/api/research/ResearchItem;"))start=field;
                else if(start!=null&&field.getOpcode()==Opcodes.GETSTATIC&&field.owner.equals("thaumcraft/api/research/ResearchCategories")&&field.name.equals("researchCategories")){end=field;break;}
            }
            if(start==null||end==null)throw new IllegalStateException("Unrecognized TC4 research-node drawing pass");
            method.instructions.insert(start,marker(true));method.instructions.insertBefore(end,marker(false));found=true;
            guardResearchLinks(method);
        }
        if(!found)throw new IllegalStateException("Missing TC4 research background renderer");
        ClassWriter writer=new ClassWriter(ClassWriter.COMPUTE_MAXS);node.accept(writer);return writer.toByteArray();
    }

    private static void guardResearchLinks(MethodNode method) {
        int guarded = 0;
        for (AbstractInsnNode instruction : method.instructions.toArray()) {
            if (!isResearchLookup(instruction)) continue;
            AbstractInsnNode categoryRead = nextInstruction(instruction);
            if (!(categoryRead instanceof FieldInsnNode)) continue;
            FieldInsnNode category = (FieldInsnNode) categoryRead;
            if (!category.owner.equals(RESEARCH) || !category.name.equals("category")) continue;

            // Both link loops compare the category, then repeat the lookup and store the target.
            AbstractInsnNode comparison = nextInstruction(nextInstruction(nextInstruction(category)));
            if (comparison.getOpcode() != Opcodes.IFEQ) throw new IllegalStateException("Unrecognized TC4 research category check");
            AbstractInsnNode duplicate = nextInstruction(comparison);
            int[] opcodes = { Opcodes.ALOAD, Opcodes.GETFIELD, Opcodes.ILOAD, Opcodes.AALOAD };
            for (int opcode : opcodes) {
                if (duplicate.getOpcode() != opcode) throw new IllegalStateException("Unrecognized TC4 research link lookup");
                duplicate = nextInstruction(duplicate);
            }
            AbstractInsnNode store = nextInstruction(duplicate);
            if (!isResearchLookup(duplicate) || store.getOpcode() != Opcodes.ASTORE)
                throw new IllegalStateException("Unrecognized TC4 research link target");

            // Reuse the original local and loop end so the lookup is done only once.
            int target = ((VarInsnNode) store).var;
            InsnList guard = new InsnList();
            guard.add(new VarInsnNode(Opcodes.ASTORE, target));
            guard.add(new VarInsnNode(Opcodes.ALOAD, target));
            guard.add(new JumpInsnNode(Opcodes.IFNULL, ((JumpInsnNode) comparison).label));
            guard.add(new VarInsnNode(Opcodes.ALOAD, target));
            method.instructions.insert(instruction, guard);
            for (int i = 0; i < opcodes.length + 2; i++)
                method.instructions.remove(nextInstruction(comparison));
            guarded++;
        }
        if (guarded != 2) throw new IllegalStateException("Expected TC4 parent and sibling link loops, found " + guarded);
    }

    private static AbstractInsnNode nextInstruction(AbstractInsnNode instruction) {
        AbstractInsnNode next = instruction.getNext();
        while (next != null && next.getOpcode() < 0) next = next.getNext();
        return next;
    }

    private static boolean isResearchLookup(AbstractInsnNode instruction) {
        if (!(instruction instanceof MethodInsnNode)) return false;
        MethodInsnNode method = (MethodInsnNode) instruction;
        return method.owner.equals(CATEGORIES) && method.name.equals("getResearch")
                && method.desc.equals("(Ljava/lang/String;)L" + RESEARCH + ";");
    }

    private static InsnList marker(boolean enabled) {
        InsnList code=new InsnList();code.add(new InsnNode(enabled?Opcodes.ICONST_1:Opcodes.ICONST_0));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC,"github/com/gengyoubo/mfcl/bridge/LegacyGuiGraphics","researchClip","(Z)V",false));return code;
    }
}
