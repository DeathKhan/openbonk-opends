# SPDX-License-Identifier: GPL-3.0-or-later
# Both Studio players start from a prepared Unity workspace. Overlay the game
# components used by the current menus, keeping nested scripts in their paths.
studio_game_root=unity/OpenBonk/Assets/Scripts/Assembly-CSharp
game_scripts=(
    "$studio_game_root"/{AndroidControllerBindings,AndroidPerformanceSettings,BetterSetting}.cs
    "$studio_game_root"/{CharacterInfoUI,CharacterMenu,MapSelectionUi,MyButtonCharacter,SelectionArrow}.cs
    "$studio_game_root"/{QuestsFooter,QuestsWindowNew,QuickQuestContainer,QuickQuestsWindow,UnlockContainer,UnlocksFooter}.cs
    "$studio_game_root"/{EncounterUi,LeaderboardUiNew,LevelupScreen,MapGenerationController,MicrowaveItemButton,OpenBonkLeaderboard,UpgradeButton}.cs
    "$studio_game_root"/Assets/Scripts/Saves___Serialization/Progression/Achievements/{MyAchievement,UnlockableBase}.cs
    "$studio_game_root"/Assets/Scripts/UI/InGame/Rewards/{EncounterData,EffectStat}.cs
)
stage_game_scripts() {
    local file
    for file in "${game_scripts[@]}"; do
        cp "$file" "$1/${file#unity/OpenBonk/Assets/}"
    done
}
