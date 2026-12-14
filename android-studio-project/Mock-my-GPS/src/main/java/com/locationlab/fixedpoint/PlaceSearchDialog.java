package com.locationlab.fixedpoint;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import com.amap.api.services.core.AMapException;
import com.github.warren_bank.mock_location.R;
import com.locationlab.fixedpoint.AmapPlaceSearch.Place;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

final class PlaceSearchDialog extends Dialog {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final EditText query;
    private final Button submit;
    private final View clear;
    private final View progress;
    private final TextView status;
    private final ArrayAdapter<Place> results;
    private Future<?> pending;
    private int revision;

    PlaceSearchDialog(Activity owner, String previousQuery, Consumer<Place> select) {
        super(owner, android.R.style.Theme_Material_Light_NoActionBar);
        setContentView(R.layout.dialog_place_search);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        query = findViewById(R.id.place_query);
        submit = findViewById(R.id.place_submit);
        clear = findViewById(R.id.place_clear);
        progress = findViewById(R.id.place_progress);
        status = findViewById(R.id.place_status);
        ListView list = findViewById(R.id.place_results);
        results = new ArrayAdapter<Place>(getContext(), R.layout.item_place_result) {
            @Override public View getView(int position, View view, ViewGroup parent) {
                if (view == null) view = getLayoutInflater().inflate(R.layout.item_place_result, parent, false);
                Place place = getItem(position);
                TextView title = view.findViewById(R.id.place_name);
                TextView address = view.findViewById(R.id.place_address);
                title.setText(place.title);
                address.setText(place.address);
                address.setVisibility(place.address.isEmpty() ? View.GONE : View.VISIBLE);
                return view;
            }
        };
        list.setAdapter(results);
        list.setOnItemClickListener((parent, row, index, id) -> {
            Place place = results.getItem(index);
            dismiss();
            select.accept(place);
        });
        findViewById(R.id.place_cancel).setOnClickListener(v -> dismiss());
        clear.setOnClickListener(v -> {
            query.setText("");
            query.requestFocus();
            getContext().getSystemService(InputMethodManager.class).showSoftInput(query, 0);
        });
        submit.setOnClickListener(v -> search());
        query.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_SEARCH ||
                    (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                if (event == null || event.getAction() == KeyEvent.ACTION_DOWN) search();
                return true;
            }
            return false;
        });
        query.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable text) {
                cancelRequest();
                clear.setVisibility(text.length() == 0 ? View.GONE : View.VISIBLE);
                results.clear();
                showStatus("同名地点较多时，可以加上城市名，例如“杭州西湖”");
            }
        });
        query.setText(previousQuery);
        query.requestFocus();
        query.selectAll();
    }

    String keyword() {
        return query.getText().toString().replace('　', ' ').trim();
    }

    private void showStatus(String message) {
        status.setText(message);
        status.setVisibility(message.isEmpty() ? View.GONE : View.VISIBLE);
        progress.setVisibility(pending == null ? View.GONE : View.VISIBLE);
        submit.setEnabled(pending == null && !keyword().isEmpty());
        submit.setAlpha(submit.isEnabled() ? 1f : 0.45f);
    }

    private void search() {
        String text = keyword();
        if (pending != null) return;
        if (text.isEmpty()) {
            showStatus("请输入地名或地址");
            return;
        }
        getContext().getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(query.getWindowToken(), 0);
        results.clear();
        Context context = getContext().getApplicationContext();
        int request = ++revision;
        pending = worker.submit(() -> {
            try {
                List<Place> places = AmapPlaceSearch.search(context, text);
                String message = places.isEmpty() ? "没有找到地点，请加上城市名或换个关键词" : "";
                main.post(() -> complete(request, places, message));
            } catch (AMapException error) {
                String message = AmapPlaceSearch.errorMessage(error.getErrorCode());
                main.post(() -> complete(request, Collections.emptyList(), message));
            } catch (RuntimeException | LinkageError error) {
                main.post(() -> complete(request, Collections.emptyList(), "高德搜索暂时不可用，请稍后重试"));
            }
        });
        showStatus("正在搜索…");
        main.postDelayed(() -> {
            cancelRequest();
            showStatus("搜索超时，请检查网络后重试");
        }, 20000);
    }

    private void complete(int request, List<Place> places, String message) {
        // A cancelled SDK call can finish after the user has changed the keyword.
        if (request != revision || !isShowing()) return;
        main.removeCallbacksAndMessages(null);
        pending = null;
        results.addAll(places);
        showStatus(message);
    }

    private void cancelRequest() {
        revision++;
        main.removeCallbacksAndMessages(null);
        if (pending != null) pending.cancel(true);
        pending = null;
    }

    @Override protected void onStop() {
        cancelRequest();
        worker.shutdownNow();
        super.onStop();
    }
}
