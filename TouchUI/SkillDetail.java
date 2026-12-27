package org.tome.mobilelab;

/** Only a number is sent. The game thread resolves its current live binding. */
final class SkillDetail {
    private static native void request(int binding);
    static void show(Controls ui,Deck.Item b){
        for(int i=0;i<SkillIcons.MODS.length;i++)if(b.mods==SkillIcons.MODS[i])
            for(int j=0;j<12;j++)if(b.code==Board.symbols[j]){
                request(12*i+j+1);return;
            }
        ui.note(Board.binding(b.code,b.mods));
    }
}
