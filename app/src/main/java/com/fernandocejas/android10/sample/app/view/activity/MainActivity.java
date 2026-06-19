package com.fernandocejas.android10.sample.app.view.activity;

import android.os.Bundle;
import android.widget.Button;
import butterknife.Bind;
import butterknife.ButterKnife;
import butterknife.OnClick;
import com.fernandocejas.android10.sample.app.R;

/**
 * Main application screen. This is the app entry point.
 */
public class MainActivity extends BaseActivity {

  @Bind(R.id.btn_LoadData) Button btn_LoadData;
  @Bind(R.id.btn_PlaySpaceInvaders) Button btn_PlaySpaceInvaders;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);
    ButterKnife.bind(this);
  }

  /**
   * Goes to the user list screen.
   */
  @OnClick(R.id.btn_LoadData)
  void navigateToUserList() {
    this.navigator.navigateToUserList(this);
  }

  /**
   * Goes to the Space Invaders game screen.
   */
  @OnClick(R.id.btn_PlaySpaceInvaders)
  void navigateToSpaceInvaders() {
    this.navigator.navigateToSpaceInvaders(this);
  }
}
