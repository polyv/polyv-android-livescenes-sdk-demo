package com.easefun.polyv.livecommon.ui.widget.itemview.adapter;

import android.os.Bundle;
import android.os.Parcelable;
import android.support.annotation.NonNull;
import android.support.v4.app.Fragment;
import android.support.v4.app.FragmentManager;
import android.support.v4.app.FragmentStatePagerAdapter;
import android.view.ViewGroup;

import com.plv.foundationsdk.log.PLVCommonLog;

import java.util.List;

/**
 * viewPagerAdapter
 */
public class PLVViewPagerAdapter extends FragmentStatePagerAdapter {
    private final List<? extends Fragment> fragments;
    private final FragmentManager fragmentManager;
    private boolean fragmentsChanged = true;

    public PLVViewPagerAdapter(FragmentManager fm, List<? extends Fragment> fragments) {
        super(fm);
        this.fragments = fragments;
        this.fragmentManager = fm;
    }

    @Override
    public void notifyDataSetChanged() {
        fragmentsChanged = true;
        super.notifyDataSetChanged();
    }

    @Override
    public Object instantiateItem(@NonNull ViewGroup container, int position) {
        if (fragmentsChanged) {
            // FragmentStatePagerAdapter 按位置缓存 Fragment；菜单插入、移除后需要同步位置。
            // 此时旧页面的移除事务已结束，新页面尚未创建，同时接回 FragmentManager 恢复的页面。
            Bundle restoredState = new Bundle();
            boolean[] menuVisibility = new boolean[fragments.size()];
            for (int i = 0; i < fragments.size(); i++) {
                Fragment fragment = fragments.get(i);
                if (fragment.isAdded() && fragment.getFragmentManager() == fragmentManager
                        && fragment.getId() == container.getId()) {
                    menuVisibility[i] = fragment.isMenuVisible();
                    fragmentManager.putFragment(restoredState, "f" + i, fragment);
                }
            }
            super.restoreState(restoredState, getClass().getClassLoader());
            for (int i = 0; i < fragments.size(); i++) {
                if (menuVisibility[i]) {
                    fragments.get(i).setMenuVisibility(true);
                }
            }
            fragmentsChanged = false;
        }
        return super.instantiateItem(container, position);
    }

    @Override
    public Parcelable saveState() {
        return null;
    }

    @Override
    public void restoreState(Parcelable state, ClassLoader loader) {
        // FIXME 不要做一只鸵鸟
        try {
            super.restoreState(state, loader);
        } catch (Exception e) {
            PLVCommonLog.exception(e);
            e.printStackTrace();
        }
    }

    @Override
    public Fragment getItem(int position) {
        return fragments.get(position);
    }

    @Override
    public int getItemPosition(@NonNull Object object) {
        final int index = fragments.indexOf(object);
        return index < 0 ? POSITION_NONE : index;
    }

    @Override
    public int getCount() {
        return fragments.size();
    }
}
