package com.LRFP.juniorMiddleFlashback;

import android.os.Bundle;
import android.telephony.TelephonyManager;
import android.util.Log;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

public final class MainHook extends XposedModule {
	private static final String TAG = "JuniorMiddleFlashback";
	private static final String PHONE_PACKAGE = "com.android.phone";
	private static final String NULL_NUMBER = "0000000000";
	private static final int CF_REASON_BUSY = 1;
	private static final int CF_ACTION_REGISTRATION = 3;
	private static final int CF_ACTION_DISABLE = 0;

	private boolean isForwardingSet;
	private Object lastITelephony;
	private Method setCallForwardingOptionMethod;

	@Override
	public void onModuleLoaded(ModuleLoadedParam param) {
		log(Log.INFO, TAG, "Loaded in process " + param.getProcessName() + " with libxposed API " + XposedInterface.LIB_API);
	}

	@Override
	public void onPackageLoaded(PackageLoadedParam param) {
		if (!PHONE_PACKAGE.equals(param.getPackageName())) {
			return;
		}

		log(Log.INFO, TAG, "Hooking " + PHONE_PACKAGE + "...");

		try {
			ClassLoader classLoader = param.getDefaultClassLoader();
			Class<?> iTelephonyClass = classLoader.loadClass("com.android.internal.telephony.ITelephony");
			Class<?> telephonyRegistryClass = classLoader.loadClass("com.android.server.TelephonyRegistry");

			Method endCallMethod = iTelephonyClass.getDeclaredMethod("endCall");
			Method getCallStateMethod = iTelephonyClass.getDeclaredMethod("getCallState");
			Method getLine1NumberMethod = iTelephonyClass.getDeclaredMethod("getLine1Number");
			setCallForwardingOptionMethod = iTelephonyClass.getDeclaredMethod(
				"setCallForwardingOption",
				int.class,
				int.class,
				String.class,
				int.class,
				Bundle.class
			);

			hook(endCallMethod)
				.setId("juniorMiddleFlashback.endCall")
				.intercept(chain -> {
					beforeEndCall(chain.getThisObject(), getCallStateMethod, getLine1NumberMethod);
					return chain.proceed();
				});

			Method notifyCallStateChangedMethod = telephonyRegistryClass.getDeclaredMethod(
				"notifyCallStateChanged",
				int.class,
				String.class
			);

			hook(notifyCallStateChangedMethod)
				.setId("juniorMiddleFlashback.notifyCallStateChanged")
				.intercept(chain -> {
					Object result = chain.proceed();
					afterNotifyCallStateChanged((Integer) chain.getArg(0));
					return result;
				});

			log(Log.INFO, TAG, "Hooks installed.");
		} catch (Throwable throwable) {
			log(Log.ERROR, TAG, "Hook setup failed.", throwable);
		}
	}

	private void beforeEndCall(Object iTelephony, Method getCallStateMethod, Method getLine1NumberMethod) {
		if (iTelephony == null) {
			return;
		}

		lastITelephony = iTelephony;

		try {
			int callState = (Integer) getCallStateMethod.invoke(iTelephony);
			if (callState != TelephonyManager.CALL_STATE_RINGING) {
				return;
			}

			String incomingNumber = (String) getLine1NumberMethod.invoke(iTelephony);
			log(Log.INFO, TAG, "Rejecting ringing call. Incoming number: " + incomingNumber);

			setCallForwardingOptionMethod.invoke(
				iTelephony,
				CF_ACTION_REGISTRATION,
				CF_REASON_BUSY,
				NULL_NUMBER,
				0,
				null
			);

			isForwardingSet = true;
			log(Log.INFO, TAG, "Busy forwarding set to " + NULL_NUMBER + ".");
		} catch (Throwable throwable) {
			log(Log.ERROR, TAG, "Failed to set busy forwarding.", throwable);
		}
	}

	private void afterNotifyCallStateChanged(int state) {
		if (!isForwardingSet || lastITelephony == null || state != TelephonyManager.CALL_STATE_IDLE) {
			return;
		}

		log(Log.INFO, TAG, "Call became idle. Disabling busy forwarding...");

		try {
			setCallForwardingOptionMethod.invoke(
				lastITelephony,
				CF_ACTION_DISABLE,
				CF_REASON_BUSY,
				"",
				0,
				null
			);
			log(Log.INFO, TAG, "Busy forwarding disabled.");
		} catch (Throwable throwable) {
			log(Log.ERROR, TAG, "Failed to disable busy forwarding.", throwable);
		} finally {
			isForwardingSet = false;
			lastITelephony = null;
		}
	}
}
