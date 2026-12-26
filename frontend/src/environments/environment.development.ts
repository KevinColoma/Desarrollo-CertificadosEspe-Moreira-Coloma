import { environment as localEnvironment } from './environment';

export const environment = {
    ...localEnvironment,
    production: false,
    authMode: 'local',
};
