// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using UnityEngine;
using Assets.Scripts.UI.InGame.Levelup;
using Assets.Scripts.Actors.Player;
using Assets.Scripts.Managers;
using Assets.Scripts.Utility;
using Assets.Scripts.Game.MapGeneration.MapEvents;
using Assets.Scripts.Saves___Serialization.Progression.Challenges;

#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
using PanelHost = OpenDS.StudioHost;
#else
using PanelHost = UnityEngine.AndroidJavaObject;
#endif
namespace OpenDS
{
    public sealed class OpenDsRun : MonoBehaviour
    {
        private PanelHost host;
        private OpenDsController frames;
        private bool running, previousChoices, inRun, previousOver, returnMenu;
        private CanvasGroup mapMask;
        private MinimapUi minimap;
        private PauseHandler pause;
        private float nextMaskSearch, nextDetail;
        private int previousDetail;
        private readonly OpenDsPreviews previews = new OpenDsPreviews();
        private readonly OpenDsDetails details = new OpenDsDetails();
        private void ReadDetails(PlayerInventory inventory)
        {
            int revision = host.Call<int>("detailRequest");
            int request = revision & 15;
            bool changed = previousDetail != revision;
            previousDetail = revision;
            if (request == 0 || (!changed && Time.unscaledTime < nextDetail)) return;
            nextDetail = request >= 4 && request <= 7 ? float.PositiveInfinity :
                Time.unscaledTime + (request == 3 ? 4f : request == 9 ? .35f : 1f);
            try { details.Publish(host, revision, inventory); }
            catch (System.Exception error) {
                // An incomplete game window must never stop the run or hide the working top controls.
                nextDetail = Time.unscaledTime + 5;
                host.Call("details", revision, System.Array.Empty<string>(), System.Array.Empty<string>());
                Debug.LogWarning("OpenDS detail unavailable: " + error.GetType().Name);
            }
        }

        private void ShowUpper(bool show)
        {
            if (show)
            {
                if (mapMask) mapMask.alpha = 1;
                return;
            }
            if (!mapMask && Time.unscaledTime >= nextMaskSearch)
            {
                nextMaskSearch = Time.unscaledTime + 1;
                minimap = FindFirstObjectByType<MinimapUi>();
                // The camera still feeds the lower panel. Hide only our own UI group.
                if (minimap && !minimap.GetComponent<CanvasGroup>())
                    mapMask = minimap.gameObject.AddComponent<CanvasGroup>();
            }
#if UNITY_ANDROID
            previews.MapBorder(host,minimap);
#endif
            if (mapMask) mapMask.alpha = 0;
        }

        private readonly OpenDsSettings options = new OpenDsSettings();
        private readonly OpenDsPauseMenu pauseMenu = new OpenDsPauseMenu();
        private readonly OpenDsOfferMask offers = new OpenDsOfferMask();
        private readonly OpenDsTitleScene titleScene = new OpenDsTitleScene();
        private readonly OpenDsSetupMask setup = new OpenDsSetupMask();
        private bool suspended;
        private void OnApplicationPause(bool paused) {
            suspended = paused;
            if (paused) pauseMenu.Restore();
            if (paused) { titleStartup=default;titleScene.Restore();options.Release();options.Clear(); choices.Clear(); offers.Restore(); setup.Restore(); ShowUpper(true); }
            nextCheck = nextPage = 0;
        }

        private LevelupScreen pendingLevel;
        private float offerDeadline;
        private OpenDsTitleStartup titleStartup;
        private Component setupOwner;
        private float setupDeadline;
        private Component pendingDecision;
        private OpenDsHandoff decisionGate;
        private ChestWindowUi pendingChest;
        private int chestPhase;
        private float chestDeadline;

        private void InspectControls(bool inspecting)
        {
            offers.Inspect(inspecting);
            setup.Inspect(inspecting);
            titleScene.Inspect(inspecting);
            pauseMenu.Inspect(inspecting);
            options.Inspect(inspecting);
        }

        private void LateUpdate()
        {
            PresentWindows();
            pauseMenu.Present(!suspended && running ? host : null, choices);
            if (suspended || !running || host==null) options.Release();
            else options.Present(host,choices);
            titleScene.Present(OpenDsChoices.TitleMenu,!suspended && running && MapController.IsMainMenu() &&
                (options.OwnsMenu || (setup.HasTitle && !OpenDsChoices.Language)));
        }
        private void PresentWindows()
        {
            bool active = !suspended && running && host != null;
            bool presentingHost = active && host.Call<bool>("isPresenting");
            var level = active ? OpenDsChoices.OpeningLevel() : null;
            if (!level || !presentingHost) pendingLevel = null;
            else {
                bool drawn = choices.HasLevel && choices.PresentedLevel(host.Call<int>("drawnOffer")) == level;
                if (drawn || pendingLevel != level) {
                    pendingLevel = level;
                    // Includes the game's input delay and two 250 ms panel polls.
                    // Never hide the only usable picker indefinitely on a failed draw.
                    offerDeadline = Time.unscaledTime + 1.25f;
                    if (!drawn) {
                        previews.Warm(level);
                        nextCheck = nextPage = 0;
                    }
                }
                if (drawn || Time.unscaledTime < offerDeadline) {
                    setup.Restore();
                    offers.Present(level);
                    return;
                }
            }
            var chest = active ? OpenDsChoices.OpeningChest() : null;
            if (!chest || !presentingHost) pendingChest = null;
            else {
                // Reserve the footer before ShowOpenButton, through the roll,
                // and again when Take appears. Only rendered tokens accept input.
                int phase = chest.b_open.gameObject.activeInHierarchy ? 1 :
                    chest.b_take.gameObject.activeInHierarchy ||
                    (chest.b_leave && chest.b_leave.gameObject.activeInHierarchy) ||
                    (chest.b_banish && chest.b_banish.gameObject.activeInHierarchy) ? 2 : 0;
                if (pendingChest != chest || phase != chestPhase) {
                    pendingChest = chest;
                    chestPhase = phase;
                    chestDeadline = Time.unscaledTime + 1.25f;
                    nextCheck = nextPage = 0;
                }
                if (phase == 0 || Time.unscaledTime < chestDeadline ||
                    choices.PresentedChest(host.Call<int>("drawnOffer")) == chest) {
                    setup.Restore();
                    offers.Present(chest);
                    return;
                }
            }
            var decision = active ? OpenDsChoices.OpeningDecision() : null;
            if (!decision || !presentingHost) { pendingDecision=null;decisionGate=default; }
            else {
                if (pendingDecision!=decision) {
                    pendingDecision=decision;

                    nextCheck=nextPage=0;
                }
                int drawn=host.Call<int>("drawnOffer");
                int revision=choices.PresentedDecision(drawn)==decision ? drawn : 0;
                if (decisionGate.Reserve(decision.GetInstanceID(),revision,drawn,Time.unscaledTime)) {
                    setup.Restore();offers.PresentDecision(decision);return;
                }
            }
            var opening = active ? OpenDsChoices.OpeningSetup() : null;
            if (opening != setupOwner) {
                setupOwner=opening;
                setupDeadline=Time.unscaledTime+1.25f;
                if (opening) nextCheck=nextPage=0;
            }
            if (presentingHost && choices.HasSetup) {
                offers.Restore();
                if (choices.PresentSetup(host.Call<int>("drawnSetup"), setup)) {
                    setupDeadline=Time.unscaledTime+1f;
                    return;
                }
                if (Time.unscaledTime < setupDeadline && choices.KeepingDetails(setup)) {
                    setup.Details.Present(setup.Details.Owner);
                    return;
                }
            }
            if (opening && OpenDsChoices.Language && choices.Title=="Language" && choices.Tokens.Length>0 &&
                host.Call<int>("drawnSetup")==choices.Tokens[0])
                setupDeadline=Time.unscaledTime+1.25f;
            bool presenting=opening && presentingHost;
            bool starting=titleStartup.Reserve(presenting,opening,Time.unscaledTime);
            if (opening && Time.unscaledTime<setupDeadline && (presenting || (starting && !OpenDsChoices.UpperOwnsSetup(opening)))) {
                offers.Restore();
                if (choices.ReserveSetup(opening,setup)) return;
            }
            offers.Restore(); setup.Restore();
        }
        private void OnDisable() { titleScene.Restore();options.Release();options.Clear(); if (frames) performance.Configure(0,false,frames); pauseMenu.Restore(); offers.Restore(); setup.Restore(); ShowUpper(true); }
        private float nextCheck, nextPage, nextProfile;
        private readonly OpenDsPerformance performance = new OpenDsPerformance();
        private int profile;
        private readonly OpenDsSurvey survey = new OpenDsSurvey();
        private readonly OpenDsCombat combat = new OpenDsCombat();
        private readonly OpenDsJournal journal = new OpenDsJournal();
        private readonly OpenDsChoices choices = new OpenDsChoices();

        [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.AfterSceneLoad)]
        private static void Install()
        {
#if UNITY_ANDROID && !UNITY_EDITOR
            // Low-RAM devices (e.g. 1 GB RG DS Plus with GammaOS): disable real-time shadows
            // for Mali-G52 GPU headroom and unload unused assets on scene changes.
            bool lowRam = SystemInfo.systemMemorySize > 0 && SystemInfo.systemMemorySize <= 1600;
            if (lowRam)
            {
                QualitySettings.shadows = UnityEngine.ShadowQuality.Disable;
            }
            UnloadUnusedFontAssets();
            UnityEngine.SceneManagement.SceneManager.sceneLoaded += (_, __) =>
            {
                UnloadUnusedFontAssets();
                if (lowRam) Resources.UnloadUnusedAssets();
            };
#endif
            if (!SystemInfo.supportsAsyncGPUReadback) return;
            var root = new GameObject("OpenDS");
            DontDestroyOnLoad(root);
            root.AddComponent<OpenDsRun>();
        }

#if UNITY_ANDROID && !UNITY_EDITOR
        // BootScene loads 86 CJK/Thai NotoSans SDF font atlases (~92 MB) and ~29 MB of raw CJK TTFs.
        // Unload unused non-active language font assets; Unity reloads them on demand if switched.
        private static void UnloadUnusedFontAssets()
        {
            var lang = Application.systemLanguage;
            bool keepKr = lang == SystemLanguage.Korean;
            bool keepJp = lang == SystemLanguage.Japanese;
            bool keepZh = lang == SystemLanguage.Chinese || lang == SystemLanguage.ChineseSimplified || lang == SystemLanguage.ChineseTraditional;
            bool keepTh = lang == SystemLanguage.Thai;
            UnloadFontType<Texture2D>(keepKr, keepJp, keepZh, keepTh);
            UnloadFontType<Font>(keepKr, keepJp, keepZh, keepTh);
        }

        private static void UnloadFontType<T>(bool keepKr, bool keepJp, bool keepZh, bool keepTh) where T : UnityEngine.Object
        {
            foreach (var obj in Resources.FindObjectsOfTypeAll<T>())
            {
                if (!obj) continue;
                string n = obj.name;
                if (n == null || !n.StartsWith("NotoSans", System.StringComparison.Ordinal)) continue;
                if ((!keepKr && n.StartsWith("NotoSansKR", System.StringComparison.Ordinal)) ||
                    (!keepJp && n.StartsWith("NotoSansJP", System.StringComparison.Ordinal)) ||
                    (!keepZh && (n.StartsWith("NotoSansTC", System.StringComparison.Ordinal) || n.StartsWith("NotoSansSC", System.StringComparison.Ordinal))) ||
                    (!keepTh && n.StartsWith("NotoSansThai", System.StringComparison.Ordinal)))
                {
                    Resources.UnloadAsset(obj);
                }
            }
        }
#endif

        // A queued reward may reuse both the very same view and identical
        // labels. Retire all previous commands immediately at the boundary.
        private void EncounterChanged()
        {
            choices.Clear();
            offers.Restore();
            nextCheck = nextPage = 0;
        }

        private void Start()
        {
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
            host = new StudioHost();
            gameObject.AddComponent<StudioInput>();
#else
            using (var unity = new AndroidJavaClass("com.unity3d.player.UnityPlayer"))
            using (var activity = unity.GetStatic<AndroidJavaObject>("currentActivity"))
                host = activity.Get<AndroidJavaObject>("openDs");
#endif
            // Ask Android for the panel before the first menu frame. The
            // startup mask only borrows native title controls, never the scene.
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
            bool candidate=true;
#else
            bool candidate=host!=null && host.Call<bool>("canStartPanel");
#endif
            if (candidate) {
                titleStartup=new OpenDsTitleStartup(true);
                running=true;
                host.Call("setPlaying",true);
            }
            journal.Listen(true);
            EncounterWindows.A_WindowOpened += EncounterChanged;
            EncounterWindows.A_WindowClosed += EncounterChanged;
            frames = gameObject.AddComponent<OpenDsController>();
            frames.enabled = false;
            frames.OnMapFrameReady += (pixels, width, height, pose) =>
                host.Call("submitFrame", pixels.ToInt64(), width, height, pose.yaw,
                    pose.origin.x, pose.origin.z, pose.radius, pose.facing,
                    pose.player.x, pose.player.z, pose.overview, pose.coverage);
        }

        private static bool Visible(GameObject view) => view && view.activeInHierarchy;
        private static bool ReportReady()
        {
            var death = UiManager.Instance ? UiManager.Instance.deathScreen : null;
            return death && death.isActiveAndEnabled && OpenDsFlow.ReportReady(
                Visible(death.leaderboardsWindow), Visible(death.victoryScreen), Visible(death.statsWindow),
                Visible(death.deadUiWindow), death.b_continue && Visible(death.b_continue.gameObject),
                death.canvasGroup ? death.canvasGroup.alpha : 1f);
        }

#if UNITY_ANDROID && !UNITY_EDITOR
        private int lastMenuSwap=-1;
#endif
        private void Update()
        {
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
            host?.Benchmark.Tick();
#endif
            if (host == null || suspended) return;
            performance.Sample(frames);
            if (Time.unscaledTime < nextCheck) return;
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
            host.Poll();
#endif
            var player = MyPlayer.Instance;
            var camera = player ? player.minimapCamera : null;
            bool menu = MapController.IsMainMenu();
            bool inventory = player && player.inventory != null && !menu;
            bool over = !menu && GameManager.Instance && GameManager.Instance.isGameOver;
            bool encounter = UiManager.Instance && UiManager.Instance.encounterWindows &&
                UiManager.Instance.encounterWindows.HasEncounter();
            bool paused = MyTime.paused || Time.timeScale == 0;
            bool modal = AlwaysUi.Instance && AlwaysUi.Instance.dynamicWindows && AlwaysUi.Instance.dynamicWindows.HasWindows();
            bool transitioning = LoadingScreen.isLoading || (TransitionUI.Instance && TransitionUI.Instance.isTransitioning);
            // Leave fades and leaderboards in Unity. A report may be several
            // seconds behind the game-over event that closes the run record.
            transitioning |= (over && !modal && !ReportReady()) ||
                (!menu && !over && !modal && !encounter && GameManager.Instance && GameManager.Instance.cutscene);
            bool cameraReady = camera && camera.isActiveAndEnabled && camera.targetTexture && camera.targetTexture.IsCreated();
            var flow = new OpenDsFlow(transitioning, menu, over, inventory, cameraReady,
                inventory && (ChallengesTracker.HasChallengeModifier("blind") || MapEventsDesert.IsActiveStorm()),
                paused, encounter, modal);
            bool ready = flow.Map;
            journal.Update(host,survey,player,menu,over,transitioning);
            if (((menu || over) && inRun) || (over && !previousOver)) { host.Call("endRun"); inRun = false; }
            previousOver = over;
            if (inventory && !over && !transitioning) inRun = true;
            // The end animation can run for seconds without a usable Continue
            // button. Keep the existing presentation and let the journal fill it.
            bool reportPending = over && !modal && transitioning && !LoadingScreen.isLoading;
            // A paused camera, restricted map or cutscene must not tear down
            // the secondary display. Android still owns lifecycle and focus.
            bool wantsPanel = flow.Panel || reportPending || running || transitioning || inventory;
            if (running != wantsPanel)
            {
                running = wantsPanel;
                host.Call("setPlaying", running);
                nextPage = 0;
            }
            bool canReturn = flow.Decisions || reportPending;
            if (returnMenu != canReturn) {
                returnMenu=canReturn;
                host.Call("setMenuOpen", canReturn);
            }
            bool visible = running && host.Call<bool>("isPresenting");
            if (visible) titleStartup=default;
            if (!visible || !inventory || over) { profile = 0; nextProfile = 0; }
            else if (Time.unscaledTime >= nextProfile)
            {
                profile = host.Call<int>("performanceProfile");
                nextProfile = Time.unscaledTime + .5f;
            }
            performance.Configure(profile,visible && ready && !paused && !encounter && !modal,frames);
            nextCheck = Time.unscaledTime + (visible ? 0.05f : 0.25f);
            ShowUpper(!visible || !ready || !host.Call<bool>("isDrawingMap"));
            if (!visible || !wantsPanel) {
                // LateUpdate releases the setup mask or renews the same
                // reservation. Destroying and re-adding a CanvasGroup here
                // would remove it just before Unity renders the frame.
                options.Clear();offers.Restore();choices.Clear();combat.Clear(host);
                frames.enabled=false;nextPage=0;previousDetail=0;return;
            }
#if UNITY_ANDROID && !UNITY_EDITOR
            previews.PanelSkin(host);
            var controls=SaveManager.Instance?SaveManager.Instance.config?.cfControlSettings:null;
            if(controls!=null && controls.swap_menu_ab!=lastMenuSwap) {
                host.Call("menuSwap",controls.swap_menu_ab!=0);
                lastMenuSwap=controls.swap_menu_ab;
            }
#endif
            if (!flow.Panel && !reportPending) {
                if (previousChoices || Time.unscaledTime>=nextPage) {
                    string state=LoadingScreen.isLoading || menu || !inventory ? "Loading…" : "Current run";
                    host.Call("publish",state,"",inventory && !LoadingScreen.isLoading ? OpenDsSurvey.Summary(player.inventory) : "",
                        inventory && !LoadingScreen.isLoading ? survey.Gear(player.inventory) : "",System.Array.Empty<string>(),System.Array.Empty<int>());
                    nextPage=Time.unscaledTime+.25f;
                }
                previousChoices=false;
                choices.Clear();options.Clear();frames.enabled=false;combat.Clear(host);
                return;
            }
            if (reportPending) {
                if (previousChoices || Time.unscaledTime >= nextPage) {
                    host.Call("publish", "Run ended", "", "", "", System.Array.Empty<string>(), System.Array.Empty<int>());
                    nextPage=Time.unscaledTime+.25f;
                }
                previousChoices=false;
                choices.Clear();options.Clear();frames.enabled=false;
                return;
            }
            ReadDetails(inventory ? player.inventory : null);
            bool hasChoices = flow.Decisions;
            if (hasChoices || ((previousDetail & 15)>=4 && (previousDetail & 15)<=11)) previews.Tick(host,details,choices);
            int command = host.Call<int>("takeCommand");
#if UNITY_ANDROID && !UNITY_EDITOR
            int uiSfx = host.Call<int>("takeUiSfx");
            if (uiSfx != 0 && AudioManager.Instance)
            {
                if ((uiSfx & 2) != 0 && command <= 3) AudioManager.Instance.PlayButtonEnter();
                else if ((uiSfx & 1) != 0 && (uiSfx & 2) == 0) AudioManager.Instance.PlayButtonSelect();
            }
#endif
            if (hasChoices && options.Tick(host,command,menu,modal)) {
                choices.Clear();offers.Restore();setup.Restore();frames.enabled=false;
                combat.Clear(host);nextPage=0;return;
            }
            if(!hasChoices)options.Clear();
            if (command == 3 && inventory && !over && !encounter && !modal)
            {
                if (!pause) pause = FindFirstObjectByType<PauseHandler>();
                if (pause && pause.pauseUi) pause.pauseUi.Toggle();
            }
            else if (command > 3 && hasChoices)
            {
                InspectControls(true);
                try { choices.Invoke(command,details); }
                finally { InspectControls(false); }
                if ((previousDetail & 15)==3) nextDetail=0;
                nextPage = 0;
            }
            if (Time.unscaledTime >= nextPage || hasChoices != previousChoices)
            {
                previousChoices = hasChoices;
                nextPage = Time.unscaledTime + (choices.HasSetupDetails || choices.InUnlocksMenu ? .05f : hasChoices ? .25f : .75f);
                if (hasChoices) {
                    InspectControls(true);
                    try { choices.Refresh(details); }
                    finally { InspectControls(false); }
                }
                else choices.Clear();
                // Utilities become interactive before the cards. Do not publish a
                // transient page containing only Skip, Refresh and Banish.
                if (hasChoices && OpenDsChoices.OpeningLevel() &&
                    (!pendingLevel || Time.unscaledTime < offerDeadline) &&
                    (choices.Tokens.Length == 0 || !choices.PresentedLevel(choices.Tokens[0]))) {
                    nextPage = 0;
                    return;
                }
                if (hasChoices && !previews.Prepare(host,choices)) {
                    nextCheck = nextPage = 0;
                    return;
                }
                if (menu && choices.Tokens.Length==0 && setupOwner && Time.unscaledTime<setupDeadline) {
                    nextCheck=nextPage=0;
                    return;
                }
                bool selecting = (hasChoices) && choices.Title.Length > 0;
                if (!selecting && (pendingDecision && decisionGate.Pending(Time.unscaledTime) ||
                    pendingChest && Time.unscaledTime<chestDeadline)) {
                    nextPage=0;
                    return;
                }
                if ((menu || over) && !selecting)
                {
                    frames.enabled = false;
                    host.Call("publish", over ? "Run ended" : "Megabonk", "", "", "",
                        System.Array.Empty<string>(), System.Array.Empty<int>());
                }
                else if (selecting)
                    host.Call("publishChoices", choices.Title, choices.RewardInfo, inventory && choices.Title!="Confirm" && choices.Title!="Quests" ? OpenDsSurvey.Summary(player.inventory) : choices.ContextInfo,
                        inventory ? survey.Gear(player.inventory) : "", choices.Labels, choices.Tokens, choices.Kinds, choices.Colors, choices.OfferInfo);
                else if (!ready || encounter || modal)
                    host.Call("publish", encounter ? "Reward" : modal ? "Confirm" : "Paused", "", "", "",
                        System.Array.Empty<string>(), System.Array.Empty<int>());
                else if (ready)
                    host.Call("publish", "", survey.Nearby(player, camera, host), OpenDsSurvey.Summary(player.inventory),
                        survey.Gear(player.inventory), System.Array.Empty<string>(), System.Array.Empty<int>());
            }
            if (!ready || menu || over) { combat.Clear(host); frames.enabled = false; return; }
            Camera stage = survey.OverviewCamera;
            int mode = host.Call<int>("mapMode", stage != null && stage != camera);
            if (mode == 0) { combat.Clear(host); frames.enabled = false; return; }
            combat.Tick(host, player.transform);
            bool useStage = mode == 2 && stage;
            Camera minimap = camera;
            if (useStage) camera = stage;
            Camera extra = camera.orthographic ? camera : null;
            float coverage = (!useStage && (mode & 8) != 0) ? 3f : 1f;
            frames.playerSource = player.transform;
            if (!frames.enabled || frames.mapRenderTexture != camera.targetTexture ||
                frames.headingSource != camera.transform || frames.overview != useStage || frames.extraSource != extra) {
                frames.enabled = false;
                ShowUpper(true);
                host.Call("resetMapFrame");
            }
            frames.extraSource = extra;
            frames.extraCoverage = coverage;
            frames.fullMapCamera = (stage != null && stage != minimap) ? stage : null;
            frames.IsFullMapOpen = false;
            frames.topMinimapCamera = (minimap != null && extra != null) ? minimap : null;
            frames.overview = useStage;
            frames.mapRenderTexture = camera.targetTexture;
            frames.headingSource = camera.transform;
            frames.facingSource = player.playerRenderer ? player.playerRenderer.transform : player.transform;
            frames.playerIcon = player.minimapCameraScript ? player.minimapCameraScript.playerIcon : null;
            frames.viewRadius = camera.orthographicSize;
            frames.enabled = true;
        }

        private void OnDestroy()
        {
            ShowUpper(true);
            offers.Restore(); setup.Restore();
            journal.Listen(false);
            EncounterWindows.A_WindowOpened -= EncounterChanged;
            EncounterWindows.A_WindowClosed -= EncounterChanged;
            previews.Close();
            if (mapMask) Destroy(mapMask);
            if (frames) frames.enabled = false;
            if (host == null) return;
            host.Call("setPlaying", false);
            host.Dispose();
        }
    }
}
#endif
