import { ApiClient } from './models/ApiClient.js';
import { AppState } from './models/AppState.js';
import { MallModel } from './models/MallModel.js';
import { ShellView } from './views/ShellView.js';
import { AppController } from './controllers/AppController.js';

window.addEventListener('DOMContentLoaded', () => {
  const state = new AppState();
  const api = new ApiClient(state);
  const model = new MallModel(state, api);
  const view = new ShellView();
  const controller = new AppController(model, view);
  controller.init();
});