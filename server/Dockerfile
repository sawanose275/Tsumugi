# Build the distribution first with :server:installDist on Linux.
FROM eclipse-temurin:17-jre
WORKDIR /opt/tsumugi
COPY server/build/install/tsumugi-server/lib/ lib/
RUN mkdir /data /home/tsumugi && chown 10001:10001 /data /home/tsumugi
ENV TSUMUGI_HOST=0.0.0.0 TSUMUGI_DATA=/data HOME=/home/tsumugi
USER 10001:10001
VOLUME ["/data"]
EXPOSE 8080
ENTRYPOINT ["java","-Duser.home=/home/tsumugi","-Djava.awt.headless=true","-cp","lib/*","com.tsumugi.server.MainKt"]
