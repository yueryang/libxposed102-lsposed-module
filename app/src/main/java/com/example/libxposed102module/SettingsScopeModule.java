package com.example.libxposed102module;

import android.util.Log;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

public final class SettingsScopeModule extends XposedModule {
	private static final String TAG = "LibXposed102Module";
	private static final String SETTINGS_PACKAGE = "com.android.settings";

	@Override
	public void onModuleLoaded(ModuleLoadedParam param) {
		log(Log.INFO, TAG, "Loaded in process " + param.getProcessName() + " with libxposed API " + XposedInterface.LIB_API);
	}

	@Override
	public void onPackageLoaded(PackageLoadedParam param) {
		if (!SETTINGS_PACKAGE.equals(param.getPackageName())) {
			return;
		}

		log(Log.INFO, TAG, "Settings package loaded; module scope is active.");
	}
}
