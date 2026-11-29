FROM gitpod/workspace-full

USER gitpod

RUN bash -c ". /home/gitpod/.sdkman/bin/sdkman-init.sh && \
    sdk install java 21.0.4-tem && \
    sdk default java 21.0.4-tem && \
    sdk install maven 3.9.9 && \
    sdk default maven 3.9.9"