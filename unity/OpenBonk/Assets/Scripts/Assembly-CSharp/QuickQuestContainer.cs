using Assets.Scripts.Saves___Serialization.Progression.Achievements;
using Assets.Scripts.Utility;
using TMPro;
using UnityEngine;
using UnityEngine.Localization;
using UnityEngine.UI;

public class QuickQuestContainer : MonoBehaviour
{
	public RawImage icon;

	public RawImage progress;

	public TextMeshProUGUI t_name;

	public TextMeshProUGUI t_desc;

	public TextMeshProUGUI t_progress;

	private MyAchievement currentAchievement;

	private void Awake()
	{
		UnityEngine.Localization.Settings.LocalizationSettings.SelectedLocaleChanged += OnLocaleChanged;
	}

	private void OnDestroy()
	{
		UnityEngine.Localization.Settings.LocalizationSettings.SelectedLocaleChanged -= OnLocaleChanged;
	}

	private void OnLocaleChanged(Locale obj)
	{
		SetQuest(currentAchievement);
	}

	public void SetQuest(MyAchievement ach)
	{
		if (ach == null || !ach.CanShowInMenu()) {
			currentAchievement = null;
			if (icon) icon.texture = null;
			if (t_name) t_name.text = string.Empty;
			if (t_desc) t_desc.text = string.Empty;
			if (t_progress) t_progress.text = string.Empty;
			if (progress) progress.transform.localScale = new Vector3(0,1,1);
			return;
		}
		currentAchievement = ach;
		bool complete = ach.IsCompleted() || ach.IsClaimed();
		icon.texture = ach.GetIcon();
		icon.color = complete ? Color.white : Color.black;
		t_name.text = ach.MenuTitle(complete);
		t_desc.text = ach.MenuSubtitle(complete);
		float value = ach.GetProgress();
		progress.transform.localScale = new Vector3(value, 1f, 1f);
		Color color = MyColorUtility.GetRedToGreenGradient(value);
		progress.color = color;
		t_progress.color = Color.Lerp(color, Color.white, .5f);
		t_progress.text = string.Format("{0} / {1}", ach.GetCurrentValue(), ach.targetValue);
	}
}
