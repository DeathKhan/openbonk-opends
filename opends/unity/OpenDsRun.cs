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
                var minimap = FindFirstObjectByType<MinimapUi>();
                // The camera still feeds the lower panel. Hide only our own UI group.
                if (minimap && !minimap.GetComponent<CanvasGroup>())
                    mapMask = minimap.gameObject.AddComponent<CanvasGroup>();
            }
            if (mapMask) mapMask.alpha = 0;
        }

        private readonly OpenDsSettings options = new OpenDsSettings();
        private readonly OpenDsOfferMask offers = new OpenDsOfferMask();
        private readonly OpenDsSetupMask setup = new OpenDsSetupMask();
        private bool suspended;
        private void OnApplicationPause(bool paused) {
            suspended = paused;
            if (paused) { options.Clear(); choices.Clear(); offers.Restore(); setup.Restore(); ShowUpper(true); }
            nextCheck = nextPage = 0;
        }

        private LevelupScreen pendingLevel;
        private float offerDeadline;

        private void LateUpdate()
        {
            var level = !suspended && running && host != null ? OpenDsChoices.OpeningLevel() : null;
            if (!level || !host.Call<bool>("isPresenting")) pendingLevel = null;
            else {
                bool drawn = choices.HasLevel && choices.PresentedLevel(host.Call<int>("drawnOffer")) == level;
                if (drawn || pendingLevel != level) {
                    pendingLevel = level;
                    // Includes the game's input delay and two 250 ms panel polls.
                    // Never hide the only usable picker indefinitely on a failed draw.
                    offerDeadline = Time.unscaledTime + 1.25f;
                    if (!drawn) nextCheck = nextPage = 0;
                }
                if (drawn || Time.unscaledTime < offerDeadline) {
                    setup.Restore();
                    offers.Present(level);
                    return;
                }
            }
            if (!suspended && running && host != null && choices.CurrentChest) {
                var chest = choices.PresentedChest(host.Call<int>("drawnOffer"));
                if (!chest && offers.Rolling(choices.CurrentChest) && host.Call<bool>("isPresenting"))
                    chest = choices.CurrentChest;
                if (chest) { setup.Restore(); offers.Present(chest); return; }
            }
            if (!suspended && running && host != null && choices.HasDecision) {
                var decision=choices.PresentedDecision(host.Call<int>("drawnOffer"));
                if(decision) { setup.Restore(); offers.PresentDecision(decision);return; }
            }
            if (!suspended && running && host != null && choices.HasSetup) {
                offers.Restore();
                if (choices.PresentSetup(host.Call<int>("drawnSetup"), setup)) return;
            }
            offers.Restore(); setup.Restore();
        }
        private void OnDisable() { options.Clear(); if (frames) performance.Configure(0,false,frames); offers.Restore(); setup.Restore(); ShowUpper(true); }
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
            if (!SystemInfo.supportsAsyncGPUReadback) return;
            var root = new GameObject("OpenDS");
            DontDestroyOnLoad(root);
            root.AddComponent<OpenDsRun>();
        }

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
            bool wantsPanel = flow.Panel;
            if (running != wantsPanel)
            {
                running = wantsPanel;
                host.Call("setPlaying", running);
                nextPage = 0;
            }
            bool canReturn = flow.Decisions;
            if (returnMenu != canReturn) {
                returnMenu=canReturn;
                host.Call("setMenuOpen", canReturn);
            }
            bool visible = running && host.Call<bool>("isPresenting");
            if (!visible || !inventory || over) { profile = 0; nextProfile = 0; }
            else if (Time.unscaledTime >= nextProfile)
            {
                profile = host.Call<int>("performanceProfile");
                nextProfile = Time.unscaledTime + .5f;
            }
            performance.Configure(profile,visible && ready && !paused && !encounter && !modal,frames);
            nextCheck = Time.unscaledTime + (visible ? 0.05f : 0.25f);
            ShowUpper(!visible || !ready || !host.Call<bool>("isDrawingMap"));
            if (!visible || !wantsPanel) { options.Clear(); offers.Restore(); setup.Restore(); choices.Clear(); combat.Clear(host); frames.enabled = false; nextPage = 0; previousDetail = 0; return; }
#if UNITY_ANDROID && !UNITY_EDITOR
            var controls=SaveManager.Instance?SaveManager.Instance.config?.cfControlSettings:null;
            if(controls!=null && controls.swap_menu_ab!=lastMenuSwap) {
                host.Call("menuSwap",controls.swap_menu_ab!=0);
                lastMenuSwap=controls.swap_menu_ab;
            }
#endif
            ReadDetails(inventory ? player.inventory : null);
            bool hasChoices = flow.Decisions;
            if (hasChoices || ((previousDetail & 15)>=4 && (previousDetail & 15)<=8)) previews.Tick(host,details,choices);
            int command = host.Call<int>("takeCommand");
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
                offers.Inspect(true); setup.Inspect(true);
                try { choices.Invoke(command); }
                finally { offers.Inspect(false); setup.Inspect(false); }
                nextPage = 0;
            }
            if (Time.unscaledTime >= nextPage || hasChoices != previousChoices)
            {
                previousChoices = hasChoices;
                nextPage = Time.unscaledTime + (hasChoices ? .25f : .75f);
                if (hasChoices) {
                    offers.Inspect(true); setup.Inspect(true);
                    try { choices.Refresh(); }
                    finally { offers.Inspect(false); setup.Inspect(false); }
                }
                else choices.Clear();
                bool selecting = (hasChoices) && choices.Title.Length > 0;
                if ((menu || over) && !selecting)
                {
                    frames.enabled = false;
                    host.Call("publish", over ? "Run ended" : "Megabonk", "", "", "",
                        System.Array.Empty<string>(), System.Array.Empty<int>());
                }
                else if (selecting)
                    host.Call("publishChoices", choices.Title, choices.RewardInfo, inventory && choices.Title!="Confirm" ? OpenDsSurvey.Summary(player.inventory) : choices.ContextInfo,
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
            if (useStage) camera = stage;
            Camera extra = (useStage ? !survey.StageLive : (mode & 8) != 0 && camera.orthographic) ? camera : null;
            frames.playerSource = player.transform;
            if (!frames.enabled || frames.mapRenderTexture != camera.targetTexture ||
                frames.headingSource != camera.transform || frames.overview != useStage || frames.extraSource != extra) {
                frames.enabled = false;
                ShowUpper(true);
                host.Call("resetMapFrame");
            }
            frames.extraSource = extra;
            frames.overview = useStage;
            frames.mapRenderTexture = camera.targetTexture;
            frames.headingSource = camera.transform;
            frames.facingSource = player.playerMovement?.orientation ? player.playerMovement.orientation : player.transform;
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
